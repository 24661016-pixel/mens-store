package com.example.mens_store.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Serialize an administrator's intake adjustment with checkout and compare the
 * snapshot they actually saw. Never replace stock changed by another order.
 * This service intentionally delegates all writes and audit logging to V3.
 */
@Service
public class MensStockIntakeGuard {
    private final JdbcTemplate jdbc;
    private final MensSizeInventory inventory;

    public MensStockIntakeGuard(JdbcTemplate jdbc, MensSizeInventory inventory) {
        this.jdbc = jdbc;
        this.inventory = inventory;
    }

    private static int readNonNegative(String raw, String field) {
        if (raw == null || !raw.matches("[0-9]{1,7}"))
            throw new IllegalArgumentException("Thiếu dữ liệu xác nhận " + field + ". Hãy tải lại trang kho.");
        int n = Integer.parseInt(raw);
        if (n > 1_000_000) throw new IllegalArgumentException("Dữ liệu tồn kho không hợp lệ: " + field);
        return n;
    }

    @Transactional
    public void apply(int productId, Map<String, String> form, String reason, String actor) {
        Integer currentTotal = jdbc.query(
            "SELECT so_luong_ton FROM san_pham WHERE san_pham_id=? FOR UPDATE",
            rs -> rs.next() ? rs.getInt(1) : null, productId);
        if (currentTotal == null) throw new IllegalArgumentException("Không tìm thấy sản phẩm.");

        int expectedTotal = readNonNegative(form.get("snapshot_total"), "tổng tồn kho");
        if (expectedTotal != currentTotal)
            throw new IllegalArgumentException("Tồn kho đã thay đổi từ " + expectedTotal + " sang " +
                currentTotal + " (có thể có đơn vừa đặt). Hãy tải lại trang trước khi lưu.");

        var product = inventory.product(productId);
        Map<String, Integer> existing = new LinkedHashMap<>();
        jdbc.query("SELECT size_code,quantity FROM mens_size_stock WHERE san_pham_id=? FOR UPDATE",
            (RowCallbackHandler) rs -> existing.put(rs.getString(1), rs.getInt(2)), productId);

        String expectedFlag = form.get("snapshot_managed");
        if (!"true".equals(expectedFlag) && !"false".equals(expectedFlag))
            throw new IllegalArgumentException("Thiếu thông tin phiên chỉnh kho. Hãy tải lại trang.");
        if (("true".equals(expectedFlag)) != (!existing.isEmpty()))
            throw new IllegalArgumentException("Trạng thái phân bổ size vừa thay đổi. Hãy tải lại trang.");

        var allowed = MensSizeInventory.sizesFor(product);
        if (!existing.isEmpty() && !existing.keySet().equals(new java.util.HashSet<>(allowed)))
            throw new IllegalArgumentException("Dữ liệu size trong MySQL không khớp danh mục, cần kiểm tra trước khi nhập.");
        for (String code : allowed) {
            int expected = readNonNegative(form.get("snapshot_" + code), "size " + code);
            int actual = existing.getOrDefault(code, 0);
            if (expected != actual)
                throw new IllegalArgumentException("Tồn size " + code + " đã thay đổi từ " + expected +
                    " sang " + actual + ". Hãy tải lại trang để tránh ghi đè đơn hàng.");
        }
        // All locks held until inventory.update finishes; it joins this transaction.
        inventory.update(productId, form, reason, actor);
    }
}
