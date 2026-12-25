package com.example.mens_store.controller;

import com.example.mens_store.service.MensSizeInventory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Read-only CSV of ACTUAL database stock. Secured by existing /quan-tri/** ADMIN rule. */
@RestController
@RequestMapping("/quan-tri/nhap-kho")
public class MensStockCsvController {
    private static final List<String> SIZE_COLUMNS = List.of(
        "S", "M", "L", "XL", "XXL", "28", "29", "30", "31", "32", "33", "34", "36", "THEO_MAU");
    private final MensSizeInventory inventory;
    private final JdbcTemplate jdbc;

    public MensStockCsvController(MensSizeInventory inventory, JdbcTemplate jdbc) {
        this.inventory = inventory;
        this.jdbc = jdbc;
    }

    private record Orders(long processing, long completed, long canceled) {}

    /** Protect Excel users against CSV formula injection in untrusted product labels. */
    private static String field(String value) {
        if (value == null) value = "";
        value = value.replace('\r', ' ').replace('\n', ' ').trim();
        if (!value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static void append(StringBuilder out, Object... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) out.append(';');
            out.append(field(cells[i] == null ? "" : String.valueOf(cells[i])));
        }
        out.append("\r\n");
    }

    public byte[] exportBytes() {
        var products = inventory.products();
        Map<Integer, List<MensSizeInventory.SizeRow>> rows = inventory.sizeOverview();
        Map<Integer, Orders> orderCounts = new HashMap<>();
        jdbc.query("SELECT ct.san_pham_id," +
          "COALESCE(SUM(CASE WHEN dh.trang_thai IN ('CHO_XAC_NHAN','DA_XAC_NHAN','DANG_GIAO') THEN ct.so_luong ELSE 0 END),0)," +
          "COALESCE(SUM(CASE WHEN dh.trang_thai='HOAN_TAT' THEN ct.so_luong ELSE 0 END),0)," +
          "COALESCE(SUM(CASE WHEN dh.trang_thai='DA_HUY' THEN ct.so_luong ELSE 0 END),0) " +
          "FROM chi_tiet_don_hang ct JOIN don_hang dh ON dh.don_hang_id=ct.don_hang_id GROUP BY ct.san_pham_id",
          (RowCallbackHandler) rs -> orderCounts.put(rs.getInt(1),
                new Orders(rs.getLong(2), rs.getLong(3), rs.getLong(4))));

        StringBuilder out = new StringBuilder(8192);
        // BOM lets Microsoft Excel recognize UTF-8 Vietnamese when opened directly.
        out.append('\ufeff');
        List<String> head = new ArrayList<>(List.of("Mã sản phẩm", "Tên sản phẩm", "Danh mục", "Màu", "Trạng thái phân bổ", "Tổng tồn (san_pham)"));
        head.addAll(SIZE_COLUMNS);
        head.addAll(List.of("Tổng size", "Chênh lệch", "Đang xử lý (chiếc)", "Hoàn tất (chiếc)", "Đã hủy (chiếc)"));
        append(out, head.toArray());

        for (var p : products) {
            var existing = rows.getOrDefault(p.id(), List.of());
            boolean managed = !existing.isEmpty();
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (var s : existing) counts.put(s.code(), s.quantity());
            long sizeSum = existing.stream().mapToLong(MensSizeInventory.SizeRow::quantity).sum();
            var allowed = new HashSet<>(MensSizeInventory.sizesFor(p));
            boolean unexpected = existing.stream().anyMatch(s -> !allowed.contains(s.code()));
            String status = !managed ? "CHUA_PHAN_BO" : ((sizeSum != p.total() || unexpected) ? "LECH_KHO" : "KHOP");
            var order = orderCounts.getOrDefault(p.id(), new Orders(0, 0, 0));
            List<Object> row = new ArrayList<>(List.of(p.sku(), p.name(), p.categoryName(), p.color(), status, p.total()));
            for (String size : SIZE_COLUMNS) {
                row.add(managed && allowed.contains(size) ? counts.getOrDefault(size, 0) : "");
            }
            row.add(managed ? sizeSum : "");
            row.add(managed ? p.total() - sizeSum : "");
            row.add(order.processing());
            row.add(order.completed());
            row.add(order.canceled());
            append(out, row.toArray());
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/xuat-csv")
    public ResponseEntity<byte[]> export() {
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=mens-store-ton-kho-tung-size.csv")
            .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
            .body(exportBytes());
    }
}
