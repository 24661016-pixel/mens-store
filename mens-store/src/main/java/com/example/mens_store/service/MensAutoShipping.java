package com.example.mens_store.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Suggests a carrier for confirmed or already-shipping orders.
 * It does not book a shipment or invent a real waybill/tracking number.
 */
@Service
public class MensAutoShipping {
    private static final Logger LOG = LoggerFactory.getLogger(MensAutoShipping.class);
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Map<String, String> NAMES = Map.of(
        "GHN", "GHN (dự kiến)",
        "GHTK", "GHTK (dự kiến)",
        "VIETTEL_POST", "Viettel Post (dự kiến)"
    );
    private static final Set<String> PROVIDERS = NAMES.keySet();
    private final JdbcTemplate jdbc;

    public record Policy(String provider, boolean enabled, LocalDateTime updatedAt) {}

    public MensAutoShipping(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Policy policy() {
        return jdbc.query(
            "SELECT provider,enabled,updated_at FROM mens_auto_shipping_policy WHERE id=1",
            (rs, row) -> new Policy(rs.getString(1), rs.getBoolean(2), rs.getObject(3, LocalDateTime.class))
        ).stream().findFirst().orElse(new Policy("NONE", false, null));
    }

    public static String displayName(String code) {
        return NAMES.getOrDefault(code, "Chưa chọn đơn vị");
    }

    /** Changes policy only; a manual shipping assignment always takes precedence. */
    @Transactional
    public void updatePolicy(String provider, boolean enabled) {
        if (provider == null || (!"NONE".equals(provider) && !PROVIDERS.contains(provider))) {
            throw new IllegalArgumentException("Đơn vị vận chuyển không hợp lệ");
        }
        if (enabled && !PROVIDERS.contains(provider)) {
            throw new IllegalArgumentException("Hãy chọn đơn vị trước khi bật tự động");
        }
        int changed = jdbc.update(
            "UPDATE mens_auto_shipping_policy SET provider=?,enabled=?,updated_at=? WHERE id=1",
            provider, enabled, LocalDateTime.now(VIETNAM));
        if (changed != 1) {
            throw new IllegalStateException("Chưa khởi tạo cấu hình vận chuyển");
        }
    }

    /** Number of eligible orders still missing a carrier (including missing shipping rows). */
    public long pendingCount() {
        return jdbc.query("""
            SELECT COUNT(*)
            FROM don_hang d
            LEFT JOIN mens_order_shipping s ON s.order_id=d.don_hang_id
            WHERE d.trang_thai IN ('DA_XAC_NHAN','DANG_GIAO')
              AND (s.carrier IS NULL OR s.carrier='')
              AND (s.carrier_tracking IS NULL OR s.carrier_tracking='')
            """, (rs,row) -> rs.getLong(1)).stream().findFirst().orElse(0L);
    }

    /** Scheduled retry: an order may already be shipping by the time the task runs. */
    @Scheduled(initialDelay = 15000, fixedDelay = 60000)
    @Transactional
    public void assignConfirmedOrders() {
        assignInternal();
    }

    /** An admin can run the same safe, idempotent operation immediately. */
    @Transactional
    public int assignNow() {
        return assignInternal();
    }

    private int assignInternal() {
        Policy current = policy();
        if (!current.enabled() || !PROVIDERS.contains(current.provider())) return 0;
        String carrier = displayName(current.provider());

        // Use LEFT JOIN so orders placed before the shipment module was installed
        // can receive a shipping row, without inventing any past carrier handoff.
        List<Long> ready = jdbc.query("""
            SELECT d.don_hang_id
            FROM don_hang d
            LEFT JOIN mens_order_shipping s ON s.order_id=d.don_hang_id
            WHERE d.trang_thai IN ('DA_XAC_NHAN','DANG_GIAO')
              AND (s.carrier IS NULL OR s.carrier='')
              AND (s.carrier_tracking IS NULL OR s.carrier_tracking='')
            ORDER BY d.don_hang_id ASC
            LIMIT 100
            """, (rs, row) -> rs.getLong(1));

        LocalDateTime when = LocalDateTime.now(VIETNAM);
        int assigned = 0;
        for (Long id : ready) {
            if (id == null || id <= 0) continue;
            int created = jdbc.update("""
                INSERT IGNORE INTO mens_order_shipping (order_id,eta_at,updated_at)
                SELECT d.don_hang_id, DATE_ADD(d.thoi_gian_dat, INTERVAL 3 DAY), ?
                FROM don_hang d
                WHERE d.don_hang_id=? AND d.trang_thai IN ('DA_XAC_NHAN','DANG_GIAO')
                """, when, id);
            if (created == 1) {
                jdbc.update("""
                    INSERT INTO mens_order_events(order_id,event_type,happened_at,message)
                    VALUES (?,'TRANG_THAI_HIEN_TAI',?,?)
                    """, id, when,
                    "Shipping history begins now; no previous handoff was inferred.");
            }
            int changed = jdbc.update("""
                UPDATE mens_order_shipping s
                JOIN don_hang d ON d.don_hang_id=s.order_id
                SET s.carrier=?, s.updated_at=?
                WHERE s.order_id=? AND d.trang_thai IN ('DA_XAC_NHAN','DANG_GIAO')
                  AND (s.carrier IS NULL OR s.carrier='')
                  AND (s.carrier_tracking IS NULL OR s.carrier_tracking='')
                """, carrier, when, id);
            if (changed == 1) {
                jdbc.update("""
                    INSERT INTO mens_order_events (order_id,event_type,happened_at,message)
                    VALUES (?,'CAP_NHAT_GIAO_HANG',?,?)
                    """, id, when,
                    "Carrier suggested: " + carrier + ". No official waybill created.");
                assigned++;
            }
        }
        if (assigned > 0) LOG.info("MENS STORE: auto-suggested carrier for {} orders", assigned);
        return assigned;
    }
}
