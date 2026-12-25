package com.example.mens_store.service;

import com.example.mens_store.config.CustomerPrincipal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Shipment events and loyalty transactions stored in the same DB transaction as each order. */
@Service("mensCommerce")
public class MensCommerce {
    public static final long VND_PER_POINT = 500;
    public static final long VND_TO_EARN_POINT = 20_000;
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private final JdbcTemplate jdbc;
    public MensCommerce(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    private static LocalDateTime now() { return LocalDateTime.now(VIETNAM); }

    public record PointEvent(long id, String eventType, long delta, long orderId, LocalDateTime time) {}
    public record ShippingEvent(String label, LocalDateTime time, String note) {}
    public record Shipment(String code, String state, LocalDateTime orderedAt,
                           LocalDateTime eta, String carrier, String carrierTracking,
                           List<ShippingEvent> events) {}
    private record OrderMeta(long id, Long account, String code, long total,
                             String status, String paid, LocalDateTime orderedAt) {}

    private OrderMeta meta(long id) {
        return jdbc.query("SELECT don_hang_id,tai_khoan_id,ma_don_hang,tong_tien,trang_thai,"
            + "trang_thai_thanh_toan,thoi_gian_dat FROM don_hang WHERE don_hang_id=?",
            (rs,n) -> new OrderMeta(rs.getLong(1),rs.getObject(2,Long.class),rs.getString(3),
                rs.getLong(4),rs.getString(5),rs.getString(6),rs.getObject(7,LocalDateTime.class)),
            id).stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đơn hàng"));
    }
    private OrderMeta metaByCode(String code) {
        return jdbc.query("SELECT don_hang_id,tai_khoan_id,ma_don_hang,tong_tien,trang_thai,"
            + "trang_thai_thanh_toan,thoi_gian_dat FROM don_hang WHERE ma_don_hang=?",
            (rs,n) -> new OrderMeta(rs.getLong(1),rs.getObject(2,Long.class),rs.getString(3),
                rs.getLong(4),rs.getString(5),rs.getString(6),rs.getObject(7,LocalDateTime.class)),
            code).stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đơn hàng"));
    }
    private boolean ensureShipment(OrderMeta order, boolean freshlyCreated) {
        LocalDateTime eta = order.orderedAt().plusDays(3);
        int inserted = jdbc.update("INSERT IGNORE INTO mens_order_shipping(order_id,eta_at,updated_at) VALUES(?,?,?)",
            order.id(),eta,now());
        if (inserted == 1) {
            if (freshlyCreated) {
                event(order.id(),"CHO_XAC_NHAN",order.orderedAt(),"Đã tiếp nhận đơn hàng");
            } else {
                // Do not pretend historical shipping timestamps were recorded.
                event(order.id(),"TRANG_THAI_HIEN_TAI",now(),
                    "Trạng thái tại thời điểm bật theo dõi; các mốc trước đó chưa được ghi nhận");
            }
        }
        return inserted == 1;
    }
    private void event(long orderId, String status, LocalDateTime when, String note) {
        jdbc.update("INSERT INTO mens_order_events(order_id,event_type,happened_at,message) VALUES(?,?,?,?)",
            orderId,status,when,note);
    }

    /** Called only from OrderRepository.insertOrder within the placement transaction. */
    public void onOrderCreated(long orderId, String code, Long accountId, int requestedPoints, long total) {
        ensureShipment(meta(orderId),true);
        if (requestedPoints < 0) throw new IllegalArgumentException("Điểm sử dụng không hợp lệ");
        if (requestedPoints == 0) return;
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (accountId == null || auth == null ||
                !(auth.getPrincipal() instanceof CustomerPrincipal principal) || principal.accountId() != accountId)
            throw new IllegalArgumentException("Chỉ tài khoản đang đăng nhập mới được sử dụng điểm");
        long points = requestedPoints;
        if (total <= 0 || points > total / (VND_PER_POINT * 5))
            throw new IllegalArgumentException("Chỉ dùng điểm giảm tối đa 20% giá trị đơn");
        ensureWallet(accountId);
        Long available = jdbc.queryForObject("SELECT points_balance FROM mens_points_wallet WHERE account_id=? FOR UPDATE",
            Long.class,accountId);
        if (available == null || points > available) throw new IllegalArgumentException("Bạn không đủ điểm để sử dụng");
        long discount = Math.multiplyExact(points,VND_PER_POINT);
        int created = jdbc.update("INSERT IGNORE INTO mens_points_discount(order_id,account_id,points_used,discount_vnd,created_at) VALUES(?,?,?,?,?)",
            orderId,accountId,points,discount,now());
        if (created != 1) throw new IllegalArgumentException("Điểm đã được xử lý cho đơn hàng này");
        int debit = jdbc.update("UPDATE mens_points_wallet SET points_balance=points_balance-? WHERE account_id=? AND points_balance>=?",
            points,accountId,points);
        if (debit != 1) throw new IllegalArgumentException("Không thể trừ điểm, hãy thử lại");
        int adjusted = jdbc.update("UPDATE don_hang SET tong_tien=tong_tien-? WHERE don_hang_id=? AND tong_tien>=?",
            discount,orderId,discount);
        if (adjusted != 1) throw new IllegalArgumentException("Không thể áp dụng giảm giá cho đơn hàng");
        jdbc.update("INSERT INTO mens_points_ledger(account_id,order_id,event_type,delta,created_at) VALUES(?,?,'SU_DUNG',?,?)",
            accountId,orderId,-points,now());
    }

    /** Called by the existing admin status change transaction after SQL update. */
    @Transactional
    public void onStatusChanged(long id, String requested) {
        OrderMeta order = meta(id);
        boolean newShipment = ensureShipment(order,false);
        event(id,requested,now(),null);
        if ("HOAN_TAT".equals(requested) && "DA_THANH_TOAN".equals(order.paid()) && order.account()!=null) {
            long earned = order.total()/VND_TO_EARN_POINT;
            if (earned > 0) {
                ensureWallet(order.account());
                int inserted = jdbc.update("INSERT IGNORE INTO mens_points_ledger(account_id,order_id,event_type,delta,created_at) VALUES(?,?,'TICH_DIEM',?,?)",
                    order.account(),id,earned,now());
                if (inserted == 1)
                    jdbc.update("UPDATE mens_points_wallet SET points_balance=points_balance+? WHERE account_id=?",
                        earned,order.account());
            }
        }
        if ("DA_HUY".equals(requested) && order.account()!=null) {
            var used = jdbc.query("SELECT points_used FROM mens_points_discount WHERE order_id=? AND account_id=?",
                (rs,n) -> rs.getLong(1),id,order.account());
            if (!used.isEmpty()) {
                ensureWallet(order.account());
                int inserted = jdbc.update("INSERT IGNORE INTO mens_points_ledger(account_id,order_id,event_type,delta,created_at) VALUES(?,?,'HOAN_DIEM',?,?)",
                    order.account(),id,used.get(0),now());
                if (inserted == 1)
                    jdbc.update("UPDATE mens_points_wallet SET points_balance=points_balance+? WHERE account_id=?",
                        used.get(0),order.account());
            }
        }
    }
    private void ensureWallet(long accountId) {
        jdbc.update("INSERT IGNORE INTO mens_points_wallet(account_id,points_balance) VALUES(?,0)",accountId);
    }
    public long pointsBalance(long accountId) {
        return jdbc.query("SELECT points_balance FROM mens_points_wallet WHERE account_id=?",
            (rs,n)->rs.getLong(1),accountId).stream().findFirst().orElse(0L);
    }
    public long currentBalance() {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        return auth!=null && auth.getPrincipal() instanceof CustomerPrincipal p ? pointsBalance(p.accountId()) : 0;
    }
    public long maximumForOrder(Number total) {
        return total==null ? 0 : Math.min(Integer.MAX_VALUE,
            Math.min(currentBalance(),Math.max(0,total.longValue())/(VND_PER_POINT*5)));
    }
    public List<PointEvent> pointEvents(long account) {
        return jdbc.query("SELECT id,event_type,delta,order_id,created_at FROM mens_points_ledger WHERE account_id=? ORDER BY id DESC LIMIT 100",
            (rs,n)->new PointEvent(rs.getLong(1),rs.getString(2),rs.getLong(3),rs.getLong(4),
                rs.getObject(5,LocalDateTime.class)), account);
    }
    public long discountForOrder(long orderId) {
        return jdbc.query("SELECT discount_vnd FROM mens_points_discount WHERE order_id=?",
            (rs,n)->rs.getLong(1),orderId).stream().findFirst().orElse(0L);
    }
    public long pointsUsed(long orderId) {
        return jdbc.query("SELECT points_used FROM mens_points_discount WHERE order_id=?",
            (rs,n)->rs.getLong(1),orderId).stream().findFirst().orElse(0L);
    }

    /** Signed guest tracking capability; the persistent key lives in MySQL, not browser state. */
    public String trackingToken(String code) {
        if (code == null || !code.matches("[A-Za-z0-9_-]{5,64}"))
            throw new IllegalArgumentException("Mã đơn hàng không hợp lệ");
        String key = jdbc.queryForObject("SELECT secret_hex FROM mens_tracking_secret WHERE id=1",String.class);
        if (key == null || key.length()!=64) throw new IllegalStateException("Chưa có khóa bảo mật tra cứu đơn");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(HexFormat.of().parseHex(key),"HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(("mens-track-v1:"+code).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) { throw new IllegalStateException("Không thể tạo mã tra cứu",ex); }
    }
    public boolean validTracking(String code,String token) {
        if (code == null || token == null || !code.matches("[A-Za-z0-9_-]{5,64}") || !token.matches("[A-Za-z0-9_-]{43}")) return false;
        byte[] actual=token.getBytes(StandardCharsets.US_ASCII);
        byte[] expected=trackingToken(code).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected,actual);
    }
    @Transactional
    public Shipment shipment(String code) {
        OrderMeta order=metaByCode(code);
        ensureShipment(order,false);
        var ship=jdbc.query("SELECT eta_at,carrier,carrier_tracking FROM mens_order_shipping WHERE order_id=?",
            (rs,n)-> new Object[]{rs.getObject(1,LocalDateTime.class),rs.getString(2),rs.getString(3)},order.id()).get(0);
        var history=jdbc.query("SELECT event_type,happened_at,message FROM mens_order_events WHERE order_id=? ORDER BY id ASC",
            (rs,n)->new ShippingEvent(label(rs.getString(1)),rs.getObject(2,LocalDateTime.class),rs.getString(3)),order.id());
        return new Shipment(order.code(),label(order.status()),order.orderedAt(),(LocalDateTime)ship[0],
            (String)ship[1],(String)ship[2],history);
    }
    public String etaInput(long id) {
        ensureShipment(meta(id),false);
        return jdbc.query("SELECT eta_at FROM mens_order_shipping WHERE order_id=?",
            (rs,n)->Optional.ofNullable(rs.getObject(1,LocalDateTime.class))
                .map(v->v.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))).orElse(""),id)
            .stream().findFirst().orElse("");
    }
    public String carrier(long id) {
        ensureShipment(meta(id),false);
        return jdbc.query("SELECT carrier FROM mens_order_shipping WHERE order_id=?",
            (rs,n)->java.util.Objects.toString(rs.getString(1), ""),id).stream().findFirst().orElse("");
    }
    public String trackingNumber(long id) {
        ensureShipment(meta(id),false);
        return jdbc.query("SELECT carrier_tracking FROM mens_order_shipping WHERE order_id=?",
            (rs,n)->java.util.Objects.toString(rs.getString(1), ""),id).stream().findFirst().orElse("");
    }
    @Transactional
    public void updateShipment(long id,LocalDateTime eta,String carrier,String tracking) {
        OrderMeta order=meta(id);
        ensureShipment(order,false);
        if (eta==null || eta.isBefore(order.orderedAt().minusDays(1)) || eta.isAfter(now().plusYears(1)))
            throw new IllegalArgumentException("Ngày giao dự kiến không hợp lệ");
        carrier=limit(carrier,100); tracking=limit(tracking,100);
        jdbc.update("UPDATE mens_order_shipping SET eta_at=?,carrier=?,carrier_tracking=?,updated_at=? WHERE order_id=?",
            eta,carrier,tracking,now(),id);
        event(id,"CAP_NHAT_GIAO_HANG",now(),"Đã cập nhật thông tin giao hàng dự kiến");
    }
    private static String limit(String text,int n) {
        if (text==null || text.isBlank()) return null;
        text=text.trim();
        if (text.length()>n || text.chars().anyMatch(ch->ch<32))
            throw new IllegalArgumentException("Thông tin vận chuyển quá dài hoặc không hợp lệ");
        return text;
    }
    public static String label(String status) {
        return switch(status) {
            case "CHO_XAC_NHAN" -> "Đã đặt hàng";
            case "DA_XAC_NHAN" -> "Đang chuẩn bị hàng";
            case "DANG_GIAO" -> "Đang giao hàng";
            case "HOAN_TAT" -> "Đã giao thành công";
            case "DA_HUY" -> "Đã hủy";
            case "CAP_NHAT_GIAO_HANG" -> "Cập nhật dự kiến giao hàng";
            case "TRANG_THAI_HIEN_TAI" -> "Bắt đầu theo dõi";
            default -> "Cập nhật đơn hàng";
        };
    }
}
