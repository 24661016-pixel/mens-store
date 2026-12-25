package com.example.mens_store.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Per-size ledger; the existing san_pham.so_luong_ton remains the aggregate. */
@Service
public class MensSizeInventory {
    public record ProductRow(int id, String sku, String name, int categoryId,
                             String categoryName, int total, boolean active,
                             String image, long price, String color) {}
    public record SizeRow(String code, String label, int quantity) {}
    public record StockView(ProductRow product, boolean managed, List<SizeRow> rows) {}
    /** A single adjustment can affect one or more independent sizes. */
    public record AuditRow(String size, int previous, int current, String reason,
                           String actor, String changedAt) {}

    private final JdbcTemplate jdbc;

    public MensSizeInventory(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<ProductRow> products() {
        return jdbc.query("SELECT p.san_pham_id,p.ma_san_pham,p.ten_san_pham,p.danh_muc_id," +
                "d.ten_danh_muc,p.so_luong_ton,p.trang_thai,p.hinh_anh,p.gia_ban,p.thong_so " +
                "FROM san_pham p JOIN danh_muc d ON d.danh_muc_id=p.danh_muc_id " +
                "ORDER BY p.san_pham_id DESC", (rs, i) -> new ProductRow(
                    rs.getInt(1), rs.getString(2), rs.getString(3), rs.getInt(4),
                    rs.getString(5), rs.getInt(6), rs.getBoolean(7),
                    rs.getString(8), rs.getLong(9), colorFrom(rs.getString(10), rs.getString(3))));
    }

    public ProductRow product(int id) {
        return jdbc.query("SELECT p.san_pham_id,p.ma_san_pham,p.ten_san_pham,p.danh_muc_id," +
                "d.ten_danh_muc,p.so_luong_ton,p.trang_thai,p.hinh_anh,p.gia_ban,p.thong_so " +
                "FROM san_pham p JOIN danh_muc d ON d.danh_muc_id=p.danh_muc_id " +
                "WHERE p.san_pham_id=?", (rs, i) -> new ProductRow(
                    rs.getInt(1), rs.getString(2), rs.getString(3), rs.getInt(4),
                    rs.getString(5), rs.getInt(6), rs.getBoolean(7),
                    rs.getString(8), rs.getLong(9), colorFrom(rs.getString(10), rs.getString(3))), id)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Không tìm thấy sản phẩm"));
    }

    /** Product colors are catalog metadata, not independent inventory variants. */
    private static String colorFrom(String specifications, String name) {
        if (specifications != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                "(?im)^[ \t]*(?:Màu sắc|Màu|Màu chủ đạo)[ \t]*:[ \t]*([^\r\n;]{1,75})")
                .matcher(specifications);
            if (m.find()) return m.group(1).strip();
        }
        if (name != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                "(?i)(trắng|đen|xanh\\s+denim|xanh\\s+navy|xanh|kem|be|xám|nâu|ghi)")
                .matcher(name);
            if (m.find()) return m.group(1);
        }
        return "Theo mẫu";
    }

    public static List<String> sizesFor(ProductRow p) {
        if (p.categoryId() == 4 || p.categoryName().toLowerCase(Locale.ROOT).contains("quần"))
            return List.of("28", "29", "30", "31", "32", "33", "34", "36");
        if (p.categoryId() == 6 || p.categoryName().toLowerCase(Locale.ROOT).contains("phụ kiện"))
            return List.of("THEO_MAU");
        return List.of("S", "M", "L", "XL", "XXL");
    }

    public static String label(String code) {
        return "THEO_MAU".equals(code) ? "Theo mẫu / Freesize" : code;
    }

    public static String normalize(String raw) {
        if (raw == null) return "";
        String s = Normalizer.normalize(raw.strip(), Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "").replace('đ', 'd').replace('Đ', 'D')
            .toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        if (List.of("THEOMAU", "FREESIZE", "FREE", "ONESIZE", "MOTCO", "TUYMAU").contains(s))
            return "THEO_MAU";
        return s;
    }

    public StockView view(int productId) {
        ProductRow p = product(productId);
        Map<String, Integer> amounts = new LinkedHashMap<>();
        jdbc.query("SELECT size_code,quantity FROM mens_size_stock WHERE san_pham_id=?", rs -> {
            amounts.put(rs.getString(1), rs.getInt(2));
        }, productId);
        List<SizeRow> rows = new ArrayList<>();
        for (String code : sizesFor(p)) rows.add(new SizeRow(code, label(code), amounts.getOrDefault(code, 0)));
        return new StockView(p, !amounts.isEmpty(), rows);
    }

    /** Bulk view of real quantities for product cards; avoids one query per product. */
    public Map<Integer, List<SizeRow>> sizeOverview() {
        Map<Integer, List<SizeRow>> overview = new LinkedHashMap<>();
        jdbc.query("SELECT san_pham_id,size_code,quantity FROM mens_size_stock " +
                "ORDER BY san_pham_id DESC,FIELD(size_code,'S','M','L','XL','XXL'," +
                "'28','29','30','31','32','33','34','36','THEO_MAU')", 
            (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                int id = rs.getInt(1);
                String size = rs.getString(2);
                int count = rs.getInt(3);
                overview.computeIfAbsent(id, k -> new ArrayList<>())
                        .add(new SizeRow(size, label(size), count));
            });
        return overview;
    }

    /** Last 30 per-size changes; shown to admins for reconciliation. */
    public List<AuditRow> history(int productId) {
        return jdbc.query("SELECT size_code,before_qty,after_qty,reason,changed_by," +
                "DATE_FORMAT(created_at,'%d/%m/%Y %H:%i') " +
                "FROM mens_size_stock_audit WHERE san_pham_id=? " +
                "ORDER BY audit_id DESC LIMIT 30", (rs, i) -> new AuditRow(
                    label(rs.getString(1)), rs.getInt(2), rs.getInt(3),
                    rs.getString(4), rs.getString(5), rs.getString(6)), productId);
    }

    /** An initial allocation must sum to the current aggregate, never invent stock. */
    @Transactional
    public void update(int id, Map<String, String> request, String reason, String actor) {
        Integer previousTotal = jdbc.query("SELECT so_luong_ton FROM san_pham WHERE san_pham_id=? FOR UPDATE",
                rs -> rs.next() ? rs.getInt(1) : null, id);
        if (previousTotal == null) throw new IllegalArgumentException("Không tìm thấy sản phẩm");
        ProductRow product = product(id);
        Map<String, Integer> before = new LinkedHashMap<>();
        jdbc.query("SELECT size_code,quantity FROM mens_size_stock WHERE san_pham_id=? FOR UPDATE", rs -> {
            before.put(rs.getString(1), rs.getInt(2));
        }, id);
        // Existing cancellable orders may predate size tracking; avoid future aggregate/size drift.
        if (before.isEmpty()) {
            Integer pending = jdbc.queryForObject(
                "SELECT COUNT(*) FROM chi_tiet_don_hang ct " +
                "JOIN don_hang dh ON dh.don_hang_id=ct.don_hang_id " +
                "WHERE ct.san_pham_id=? AND dh.trang_thai IN ('CHO_XAC_NHAN','DA_XAC_NHAN')",
                Integer.class, id);
            if (pending != null && pending > 0)
                throw new IllegalArgumentException(
                    "Sản phẩm còn đơn cũ chờ xác nhận/đã xác nhận. Hãy xử lý các đơn có thể hủy trước khi bắt đầu phân bổ size.");
        }
        List<String> allowed = sizesFor(product);
        if (!before.isEmpty() && !before.keySet().equals(new java.util.HashSet<>(allowed)))
            throw new IllegalArgumentException("Danh sách size hiện tại không khớp. Cần kiểm tra dữ liệu trước khi sửa.");
        Map<String,Integer> after = new LinkedHashMap<>();
        long total = 0;
        for (String size : allowed) {
            String value = request.get("size_" + size);
            if (value == null || !value.matches("[0-9]{1,7}"))
                throw new IllegalArgumentException("Số lượng size " + label(size) + " phải là số nguyên không âm.");
            int n = Integer.parseInt(value);
            if (n > 1_000_000) throw new IllegalArgumentException("Mỗi size tối đa 1.000.000 sản phẩm.");
            after.put(size, n);
            total += n;
        }
        if (total > 1_000_000) throw new IllegalArgumentException("Tổng tồn kho không được vượt 1.000.000.");
        // MSIV7_AUTO_AGGREGATE: a truly empty product may receive its first stock receipt.
        // Nonempty legacy aggregates MUST be reconciled before creating size rows.
        boolean firstReceipt = before.isEmpty() && previousTotal == 0 && total > 0;
        if (before.isEmpty() && total != previousTotal && !firstReceipt)
            throw new IllegalArgumentException("Lần đầu phân bổ phải đủ " + previousTotal +
                " sản phẩm đang có. Nếu tồn thực tế khác, hãy kiểm kê tổng tồn trước.");
        if ((firstReceipt || (!before.isEmpty() && total != previousTotal)) &&
                (reason == null || reason.isBlank()))
            throw new IllegalArgumentException("Nhập lý do nhập hàng/kiểm kê khi thay đổi tổng tồn kho.");
        String why = before.isEmpty() ? (firstReceipt ? reason.trim() : "Phân bổ tồn kho ban đầu") :
            ((reason == null || reason.isBlank()) ? "Điều chỉnh phân bố giữa các size" : reason.trim());
        if (why.length() > 255) throw new IllegalArgumentException("Lý do tối đa 255 ký tự.");
        String who = actor == null || actor.isBlank() ? "admin" : actor.strip();
        if (who.length() > 120) who = who.substring(0, 120);
        for (String size : allowed) {
            int next = after.get(size);
            int old = before.getOrDefault(size, 0);
            jdbc.update("INSERT INTO mens_size_stock(san_pham_id,size_code,quantity) VALUES(?,?,?) " +
                "ON DUPLICATE KEY UPDATE quantity=VALUES(quantity)", id, size, next);
            if (before.isEmpty() || next != old)
                jdbc.update("INSERT INTO mens_size_stock_audit" +
                    "(san_pham_id,size_code,before_qty,after_qty,reason,changed_by) VALUES(?,?,?,?,?,?)",
                    id, size, old, next, why, who);
        }
        jdbc.update("UPDATE san_pham SET so_luong_ton=? WHERE san_pham_id=?", total, id);
    }

    /** Called from OrderRepository.insertLine inside the checkout transaction. */
    @Transactional
    public void reserveForLine(long orderId, int productId, String rawSize, int qty) {
        if (qty < 1) throw new IllegalArgumentException("Số lượng đặt hàng không hợp lệ.");
        Integer managed = jdbc.queryForObject("SELECT COUNT(*) FROM mens_size_stock WHERE san_pham_id=?",
                Integer.class, productId);
        if (managed == null || managed == 0) return; // Legacy product: not yet allocated by Admin.
        String size = normalize(rawSize);
        if (size.isEmpty()) throw new IllegalArgumentException("Vui lòng chọn size trước khi đặt hàng.");
        int changed = jdbc.update("UPDATE mens_size_stock SET quantity=quantity-? " +
                "WHERE san_pham_id=? AND size_code=? AND quantity>=?", qty, productId, size, qty);
        if (changed != 1)
            throw new IllegalArgumentException("Size " + label(size) + " đã hết hoặc không đủ hàng.");
        jdbc.update("INSERT INTO mens_size_reservation(don_hang_id,san_pham_id,size_code,quantity) " +
                "VALUES(?,?,?,?) ON DUPLICATE KEY UPDATE quantity=quantity+VALUES(quantity)",
                orderId, productId, size, qty);
    }

    /** Called from OrderRepository.restock during a legitimate order cancellation. */
    @Transactional
    public void restoreForCanceledOrder(long orderId) {
        record Reservation(int productId, String size, int qty) {}
        List<Reservation> reservations = jdbc.query("SELECT san_pham_id,size_code,quantity " +
                "FROM mens_size_reservation WHERE don_hang_id=? AND restored=0 FOR UPDATE",
                (rs, i) -> new Reservation(rs.getInt(1), rs.getString(2), rs.getInt(3)), orderId);
        for (Reservation r : reservations) {
            int n = jdbc.update("UPDATE mens_size_stock SET quantity=quantity+? " +
                "WHERE san_pham_id=? AND size_code=?", r.qty(), r.productId(), r.size());
            if (n != 1) throw new IllegalStateException("Không thể hoàn kho cho size " + r.size());
        }
        if (!reservations.isEmpty())
            jdbc.update("UPDATE mens_size_reservation SET restored=1 WHERE don_hang_id=? AND restored=0", orderId);
    }
}
