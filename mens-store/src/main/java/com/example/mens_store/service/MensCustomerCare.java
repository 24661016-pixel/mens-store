package com.example.mens_store.service;

import com.example.mens_store.config.CustomerPrincipal;
import com.example.mens_store.repository.OrderRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Order-owner verified customer care. All state changes are transactional. */
@Service("mensCustomerCare")
public class MensCustomerCare {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private final JdbcTemplate jdbc;
    private final OrderService orderService;
    private final OrderRepository orders;
    private final MensCommerce commerce;

    public record CareOrder(long id, String code, Long accountId, String status, LocalDateTime createdAt,
                            String customerName, long total) {}
    public record CareRequest(long id, long orderId, String kind, String reason, String details, String adminNote,
                              String status, LocalDateTime createdAt) {}
    public record ProductChoice(long id, String name) {}
    public record Review(long id, long orderId, long productId, String productName, int rating,
                         String comment, LocalDateTime createdAt, boolean visible) {}

    public MensCustomerCare(JdbcTemplate jdbc, OrderService orderService, OrderRepository orders,
                             MensCommerce commerce) {
        this.jdbc=jdbc; this.orderService=orderService; this.orders=orders; this.commerce=commerce;
    }
    private static LocalDateTime now() { return LocalDateTime.now(VIETNAM); }
    public static Long account(Authentication authentication) {
        if (authentication!=null && authentication.isAuthenticated()
            && authentication.getPrincipal() instanceof CustomerPrincipal p) return p.accountId();
        return null;
    }
    private static final Map<String,String> CANCEL_REASONS=Map.of(
        "DAT_NHAM","Đặt nhầm sản phẩm", "SAI_SIZE","Chọn sai kích cỡ",
        "SAI_DIA_CHI","Cần thay đổi địa chỉ", "KHONG_CON_NHU_CAU","Không còn nhu cầu",
        "KHAC","Lý do khác");
    private static final Map<String,String> RETURN_REASONS=Map.of(
        "SAI_SAN_PHAM","Giao sai sản phẩm", "SAI_SIZE","Sai size đã đặt",
        "LOI_HONG","Sản phẩm bị lỗi hoặc hư hỏng", "KHONG_DUNG_MO_TA","Không đúng mô tả",
        "KHAC","Lý do khác");
    public Map<String,String> cancelReasons(){return CANCEL_REASONS;}
    public Map<String,String> returnReasons(){return RETURN_REASONS;}

    private CareOrder get(String code, boolean lock) {
        if (code==null || !code.matches("MS[A-Za-z0-9]{12,45}"))
            throw new IllegalArgumentException("Mã đơn không hợp lệ");
        String sql="SELECT don_hang_id,ma_don_hang,tai_khoan_id,trang_thai,thoi_gian_dat,ten_nguoi_nhan,tong_tien "
            +"FROM don_hang WHERE ma_don_hang=?"+(lock?" FOR UPDATE":"");
        return jdbc.query(sql,(rs,n)->new CareOrder(rs.getLong(1),rs.getString(2),rs.getObject(3,Long.class),
            rs.getString(4),rs.getObject(5,LocalDateTime.class),rs.getString(6),rs.getLong(7)),code)
            .stream().findFirst().orElseThrow(()->new IllegalArgumentException("Không tìm thấy đơn hàng"));
    }
    private CareOrder authorized(String code, Long accountId, String trackingToken, boolean lock) {
        CareOrder order=get(code,lock);
        if (trackingToken!=null) {
            if (!commerce.validTracking(order.code(),trackingToken)) throw new AccessDeniedException("Không có quyền xem đơn này");
        } else if (accountId==null || !accountId.equals(order.accountId())) {
            throw new AccessDeniedException("Đơn hàng không thuộc tài khoản đang đăng nhập");
        }
        return order;
    }
    public CareOrder view(String code, Long accountId, String token) {
        return authorized(code,accountId,token,false);
    }
    private static String comment(String text,int min,int max) {
        String s=text==null?"":text.strip();
        if (s.length()<min || s.length()>max) throw new IllegalArgumentException("Nội dung từ "+min+" đến "+max+" ký tự");
        return s;
    }
    public List<ProductChoice> products(long orderId) {
        return jdbc.query("SELECT DISTINCT san_pham_id,ten_san_pham FROM chi_tiet_don_hang WHERE don_hang_id=?",
            (rs,n)->new ProductChoice(rs.getLong(1),rs.getString(2)),orderId);
    }
    public boolean hasRequest(long orderId,String kind) {
        Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM mens_care_requests WHERE order_id=? AND kind=?",
            Integer.class,orderId,kind);
        return count!=null && count>0;
    }
    public boolean canReturn(CareOrder o) {
        if (!"HOAN_TAT".equals(o.status())) return false;
        var deliveredRows=jdbc.query("SELECT MAX(happened_at) FROM mens_order_events "
            +"WHERE order_id=? AND event_type='HOAN_TAT'",(rs,n)->rs.getObject(1,LocalDateTime.class),o.id());
        LocalDateTime delivered=deliveredRows.isEmpty()?null:deliveredRows.get(0);
        return delivered!=null && !delivered.isAfter(now()) && !delivered.plusDays(7).isBefore(now())
            && !hasRequest(o.id(),"RETURN");
    }
    public List<CareRequest> requests(long orderId) {
        return jdbc.query("SELECT id,order_id,kind,reason,details,admin_note,status,created_at FROM mens_care_requests "
            +"WHERE order_id=? ORDER BY id DESC",(rs,n)->new CareRequest(rs.getLong(1),rs.getLong(2),
                rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),
                rs.getObject(8,LocalDateTime.class)),orderId);
    }
    public List<CareRequest> allRequests() {
        return jdbc.query("SELECT id,order_id,kind,reason,details,admin_note,status,created_at FROM mens_care_requests "
            +"ORDER BY id DESC LIMIT 200",(rs,n)->new CareRequest(rs.getLong(1),rs.getLong(2),
                rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),
                rs.getObject(8,LocalDateTime.class)));
    }
    @Transactional
    public void cancel(String code,Long accountId,String token,String reason,String details) {
        if (reason==null || !CANCEL_REASONS.containsKey(reason)) throw new IllegalArgumentException("Vui lòng chọn lý do hủy đơn");
        String detail=details==null?"":details.strip();
        if(detail.length()>500)throw new IllegalArgumentException("Ghi chú tối đa 500 ký tự");
        CareOrder order=authorized(code,accountId,token,true);
        if (!"CHO_XAC_NHAN".equals(order.status()))
            throw new IllegalArgumentException("Chỉ hủy được đơn còn chờ xác nhận. Đơn đã xác nhận hoặc đang giao không thể tự hủy.");
        orderService.changeStatus(order.id(),"DA_HUY");
        jdbc.update("INSERT INTO mens_care_requests(order_id,kind,reason,details,status,created_at) "
            +"VALUES(?,'CANCEL',?,?,'DA_XU_LY',?)",order.id(),reason,detail,now());
    }
    @Transactional
    public void requestReturn(String code,Long accountId,String token,String reason,String details) {
        if(reason==null || !RETURN_REASONS.containsKey(reason)) throw new IllegalArgumentException("Vui lòng chọn lý do trả hàng");
        String detail=comment(details,10,500);
        CareOrder order=authorized(code,accountId,token,true);
        if(!canReturn(order)) throw new IllegalArgumentException("Chỉ yêu cầu trả hàng trong 7 ngày sau khi giao thành công, mỗi đơn một yêu cầu.");
        jdbc.update("INSERT INTO mens_care_requests(order_id,kind,reason,details,status,created_at) "
            +"VALUES(?,'RETURN',?,?,'MOI',?)",order.id(),reason,detail,now());
    }
    @Transactional
    public void review(String code,Long accountId,String token,long productId,int rating,String text) {
        if (rating<1 || rating>5) throw new IllegalArgumentException("Chọn từ 1 đến 5 sao");
        String review=comment(text,10,1000);
        CareOrder order=authorized(code,accountId,token,true);
        if(!"HOAN_TAT".equals(order.status())) throw new IllegalArgumentException("Chỉ đánh giá sản phẩm của đơn đã giao thành công");
        Integer matched=jdbc.queryForObject("SELECT COUNT(*) FROM chi_tiet_don_hang WHERE don_hang_id=? AND san_pham_id=?",
            Integer.class,order.id(),productId);
        if(matched==null || matched==0) throw new IllegalArgumentException("Sản phẩm không thuộc đơn hàng");
        jdbc.update("INSERT INTO mens_product_reviews(order_id,product_id,account_id,rating,comment_text,visible,created_at) "
            +"VALUES(?,?,?,?,?,0,?)",order.id(),productId,order.accountId(),rating,review,now());
    }
    public List<Review> reviews(long productId) {
        return jdbc.query("SELECT r.id,r.order_id,r.product_id,COALESCE(s.ten_san_pham,'Sản phẩm')," 
           +"r.rating,r.comment_text,r.created_at,r.visible FROM mens_product_reviews r "
           +"LEFT JOIN san_pham s ON r.product_id=s.san_pham_id WHERE r.product_id=? AND r.visible=1 "
           +"ORDER BY r.id DESC LIMIT 50",(rs,n)->new Review(rs.getLong(1),rs.getLong(2),rs.getLong(3),
               rs.getString(4),rs.getInt(5),rs.getString(6),rs.getObject(7,LocalDateTime.class),rs.getBoolean(8)),productId);
    }
    public List<Review> allReviews() {
        return jdbc.query("SELECT r.id,r.order_id,r.product_id,COALESCE(s.ten_san_pham,'Sản phẩm')," 
           +"r.rating,r.comment_text,r.created_at,r.visible FROM mens_product_reviews r "
           +"LEFT JOIN san_pham s ON r.product_id=s.san_pham_id ORDER BY r.id DESC LIMIT 200",
           (rs,n)->new Review(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getString(4),
               rs.getInt(5),rs.getString(6),rs.getObject(7,LocalDateTime.class),rs.getBoolean(8)));
    }
    public boolean reviewed(long orderId,long productId) {
        Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM mens_product_reviews WHERE order_id=? AND product_id=?",
            Integer.class,orderId,productId);
        return count!=null && count>0;
    }
    @Transactional
    public void processReturn(long requestId,String status,String adminNote) {
        String note=adminNote==null?"":adminNote.strip();
        if(note.length()>500)throw new IllegalArgumentException("Ghi chú tối đa 500 ký tự");
        if("TU_CHOI".equals(status) && note.length()<10)
            throw new IllegalArgumentException("Từ chối yêu cầu cần ghi lý do ít nhất 10 ký tự");
        var existing=jdbc.query("SELECT status FROM mens_care_requests WHERE id=? AND kind='RETURN' FOR UPDATE",
            (rs,n)->rs.getString(1),requestId);
        if(existing.isEmpty())throw new IllegalArgumentException("Không tìm thấy yêu cầu trả hàng");
        String current=existing.get(0);
        boolean allowed=switch(current) {
            case "MOI" -> List.of("DANG_XU_LY","CHAP_NHAN","TU_CHOI").contains(status);
            case "DANG_XU_LY" -> List.of("CHAP_NHAN","TU_CHOI").contains(status);
            case "CHAP_NHAN" -> "HOAN_THANH".equals(status);
            default -> false;
        };
        if(!allowed)throw new IllegalArgumentException("Chuyển trạng thái trả hàng không hợp lệ");
        int changed=jdbc.update("UPDATE mens_care_requests SET status=?,admin_note=?,processed_at=? "
            +"WHERE id=? AND kind='RETURN' AND status=?",status,note,now(),requestId,current);
        if(changed!=1) throw new IllegalArgumentException("Yêu cầu đã được cập nhật bởi người khác");
        // No automatic restock or refund. Staff manually verifies return and bank/COD settlement.
    }
    public void moderateReview(long reviewId,boolean visible) {
        int n=jdbc.update("UPDATE mens_product_reviews SET visible=? WHERE id=?",visible,reviewId);
        if(n!=1) throw new IllegalArgumentException("Không tìm thấy đánh giá");
    }
}
