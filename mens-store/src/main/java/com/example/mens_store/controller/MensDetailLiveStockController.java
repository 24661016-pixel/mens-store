package com.example.mens_store.controller;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Product-detail stock API. Reads real MySQL values; never fabricates per-size quantities. */
@RestController
public class MensDetailLiveStockController {
    private final JdbcTemplate jdbc;

    public MensDetailLiveStockController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private record ProductStock(int total, boolean active) {}

    @GetMapping("/san-pham/{id}/ton-kho-thuc-te")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> read(@PathVariable("id") int id) {
        if (id <= 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        List<ProductStock> products = jdbc.query(
            "SELECT so_luong_ton,trang_thai FROM san_pham WHERE san_pham_id=?",
            (rs, n) -> new ProductStock(rs.getInt(1), rs.getBoolean(2)), id);
        if (products.isEmpty() || !products.get(0).active())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        int total = products.get(0).total();
        // The size-stock migration might not have been installed yet. No destructive queries.
        Integer hasTable = jdbc.queryForObject(
            "SELECT COUNT(*) FROM information_schema.tables " +
            "WHERE table_schema=DATABASE() AND table_name='mens_size_stock'",
            Integer.class);
        List<Map<String, Object>> sizes = new ArrayList<>();
        if (hasTable != null && hasTable > 0) {
            jdbc.query("SELECT size_code,quantity FROM mens_size_stock " +
                    "WHERE san_pham_id=? ORDER BY FIELD(size_code, " +
                    "'S','M','L','XL','XXL','28','29','30','31','32','33','34','36','THEO_MAU'),size_code",
                (RowCallbackHandler) rs -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    String code = rs.getString(1);
                    row.put("code", code);
                    row.put("label", "THEO_MAU".equals(code) ? "Theo mẫu" : code);
                    row.put("quantity", rs.getInt(2));
                    sizes.add(row);
                }, id);
        }
        boolean managed = !sizes.isEmpty();
        long sizeTotal = sizes.stream().mapToLong(row -> (Integer) row.get("quantity")).sum();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("productId", id);
        result.put("total", total);
        result.put("managed", managed);
        result.put("consistent", !managed || sizeTotal == total);
        result.put("sizes", sizes);
        result.put("checkedAt", OffsetDateTime.now(ZoneOffset.UTC).toString());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
    }
}
