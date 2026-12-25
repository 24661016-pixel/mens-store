package com.example.mens_store.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Store-owned tracking code. It is NOT an official GHN/GHTK/Viettel Post waybill. */
@Service
public class MensTrackingActionV2Service {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Map<String, String> PROVIDERS = Map.of(
        "GHN", "GHN (dự kiến)",
        "GHTK", "GHTK (dự kiến)",
        "VIETTEL_POST", "Viettel Post (dự kiến)");
    private static final Set<String> ELIGIBLE = Set.of("DA_XAC_NHAN", "DANG_GIAO");
    private final JdbcTemplate jdbc;

    public MensTrackingActionV2Service(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Reference(String code, String provider) {}
    private record Shipping(String carrier, String officialCode) {}

    public static boolean isProvider(String code) {
        return code != null && PROVIDERS.containsKey(code.strip().toUpperCase(Locale.ROOT));
    }

    /** Create the additive table on explicit admin action, never on application startup. */
    public void ensureTable() {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS mens_internal_tracking (
              order_id BIGINT NOT NULL PRIMARY KEY,
              internal_code VARCHAR(52) NOT NULL UNIQUE,
              provider_code VARCHAR(24) NOT NULL,
              created_at DATETIME NOT NULL,
              INDEX idx_internal_provider_created(provider_code,created_at)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
    }

    public Optional<Reference> current(long id) {
        if (id <= 0) return Optional.empty();
        var rows = jdbc.query("""
            SELECT internal_code, provider_code FROM mens_internal_tracking WHERE order_id=?
            """, (rs, i) -> new Reference(rs.getString(1), rs.getString(2)), id);
        return rows.stream().findFirst();
    }

    /** MySQL row locks and a unique order_id ensure code creation is idempotent. */
    @Transactional
    public Reference assign(long id, String requested) {
        if (id <= 0) throw new IllegalArgumentException("Mã đơn không hợp lệ");
        String provider = requested == null ? "" : requested.strip().toUpperCase(Locale.ROOT);
        String label = PROVIDERS.get(provider);
        if (label == null) throw new IllegalArgumentException("Hãng vận chuyển không hợp lệ");

        List<String> states = jdbc.query("""
            SELECT trang_thai FROM don_hang WHERE don_hang_id=? FOR UPDATE
            """, (rs, row) -> rs.getString(1), id);
        if (states.isEmpty()) throw new IllegalArgumentException("Không tìm thấy đơn hàng");
        String state = states.get(0);
        if (!ELIGIBLE.contains(state))
            throw new IllegalStateException("Chỉ được tạo mã khi đơn đã xác nhận hoặc đang giao");

        var old = current(id);
        if (old.isPresent()) {
            if (!provider.equals(old.get().provider()))
                throw new IllegalStateException("Đơn đã có mã theo dõi của hãng khác; không thay hãng tự động");
            return old.get();
        }
        LocalDateTime now = LocalDateTime.now(VN);
        jdbc.update("""
            INSERT IGNORE INTO mens_order_shipping(order_id,eta_at,updated_at)
            SELECT don_hang_id,DATE_ADD(thoi_gian_dat, INTERVAL 3 DAY),?
            FROM don_hang WHERE don_hang_id=?
            """, now, id);
        List<Shipping> ships = jdbc.query("""
            SELECT carrier,carrier_tracking FROM mens_order_shipping WHERE order_id=? FOR UPDATE
            """, (rs, row) -> new Shipping(rs.getString(1), rs.getString(2)), id);
        if (ships.isEmpty()) throw new IllegalStateException("Không có thông tin vận chuyển của đơn");
        Shipping ship = ships.get(0);
        if (hasText(ship.officialCode()))
            throw new IllegalStateException("Đơn đã có mã vận đơn chính thức; không tạo mã thay thế");
        String currentCarrier = ship.carrier() == null ? "" : ship.carrier().trim();
        if (hasText(currentCarrier) && !currentCarrier.equals(label) && !currentCarrier.equals(provider)) {
            if (!currentCarrier.endsWith(" (dự kiến)") || "DANG_GIAO".equals(state))
                throw new IllegalStateException("Đã phân công hãng khác; kiểm tra trước khi đổi hãng");
        }
        jdbc.update("""
            UPDATE mens_order_shipping SET carrier=?,updated_at=?
            WHERE order_id=? AND (carrier_tracking IS NULL OR carrier_tracking='')
            """, label, now, id);

        byte[] bytes = new byte[12];
        RANDOM.nextBytes(bytes);
        String code = "MT-" + provider + "-" + HexFormat.of().withUpperCase().formatHex(bytes);
        jdbc.update("""
            INSERT INTO mens_internal_tracking(order_id,internal_code,provider_code,created_at)
            VALUES (?,?,?,?)
            """, id, code, provider, now);
        jdbc.update("""
            INSERT INTO mens_order_events(order_id,event_type,happened_at,message)
            VALUES (?,'CAP_NHAT_GIAO_HANG',?,?)
            """, id, now, "Đã gán " + label + " và tạo mã theo dõi MENS STORE " + code
                + " (không phải mã vận đơn của hãng)");
        return new Reference(code, provider);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
