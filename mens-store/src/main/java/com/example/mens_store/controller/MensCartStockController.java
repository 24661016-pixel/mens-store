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

/** Read-only stock snapshot for the customer's cart. No schema mutation or stock allocation. */
@RestController
public class MensCartStockController {
    private final JdbcTemplate jdbc;

    public MensCartStockController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private record ProductStock(int total, boolean active) {}

    @Transactional(readOnly = true)
    @GetMapping("/gio-hang/ton-kho/{id}")
    public ResponseEntity<Map<String, Object>> read(@PathVariable("id") int id) {
        if (id <= 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        // The aggregate is always read from the authoritative product table.
        List<ProductStock> products = jdbc.query(
            "SELECT so_luong_ton,trang_thai FROM san_pham WHERE san_pham_id=?",
            (rs, n) -> new ProductStock(rs.getInt(1), rs.getBoolean(2)), id);
        if (products.isEmpty() || !products.get(0).active())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        int total = products.get(0).total();

        // The per-size table is optional. Never invent sizes from an aggregate quantity.
        Integer tableExists = jdbc.queryForObject(
            "SELECT COUNT(*) FROM information_schema.tables " +
            "WHERE table_schema=DATABASE() AND table_name='mens_size_stock'",
            Integer.class);
        List<Map<String, Object>> sizes = new ArrayList<>();
        if (tableExists != null && tableExists > 0) {
            jdbc.query("SELECT size_code,quantity FROM mens_size_stock " +
                    "WHERE san_pham_id=? ORDER BY FIELD(size_code," +
                    "'S','M','L','XL','XXL','28','29','30','31','32','33','34','36','THEO_MAU'),size_code",
                (RowCallbackHandler) rs -> {
                    Map<String,Object> size = new LinkedHashMap<>();
                    String code = rs.getString(1);
                    size.put("code", code);
                    size.put("label", "THEO_MAU".equals(code) ? "Theo mẫu / Freesize" : code);
                    size.put("quantity", rs.getInt(2));
                    sizes.add(size);
                }, id);
        }
        boolean managed = !sizes.isEmpty();
        long sum = sizes.stream().mapToLong(s -> (Integer) s.get("quantity")).sum();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("productId", id);
        body.put("total", total);
        body.put("managed", managed);
        body.put("consistent", !managed || sum == total);
        body.put("sizes", sizes);
        body.put("checkedAt", OffsetDateTime.now(ZoneOffset.UTC).toString());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
