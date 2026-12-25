package com.example.mens_store.config;

import com.example.mens_store.service.MensSizeInventory;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class CatalogSeed implements CommandLineRunner {
    private final JdbcTemplate db;
    private final MensSizeInventory inventory;

    public CatalogSeed(JdbcTemplate db, MensSizeInventory inventory) {
        this.db = db;
        this.inventory = inventory;
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public void run(String... args) throws Exception {
        // Only initialize a new schema. Do not restore deleted demo items on an existing store.
        if (db.queryForObject("SELECT EXISTS(SELECT 1 FROM san_pham) OR EXISTS(SELECT 1 FROM danh_muc) OR EXISTS(SELECT 1 FROM don_hang)", Integer.class)!=0)
            return;
        String input = new ClassPathResource("data.sql").getContentAsString(StandardCharsets.UTF_8);
        // Split only on the two statement terminators. Descriptions contain semicolons.
        for (String sql : input.split(";[ \\t]*(?:\\r?\\n|$)"))
            if (!sql.isBlank()) db.execute(sql.strip());
        var products = inventory.products();
        if (products.size()!=20) throw new IllegalStateException("Cần đủ 20 sản phẩm mẫu.");
        for (var p : products) {
            var sizes = MensSizeInventory.sizesFor(p);
            for (int i=0;i<sizes.size();i++) {
                int qty=p.total()/sizes.size()+(i<p.total()%sizes.size()?1:0);
                db.update("INSERT INTO mens_size_stock (san_pham_id,size_code,quantity) VALUES (?,?,?)",
                        p.id(),sizes.get(i),qty);
            }
        }
    }
}
