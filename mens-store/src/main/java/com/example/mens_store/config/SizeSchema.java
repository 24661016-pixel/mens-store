package com.example.mens_store.config;

import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Additive, repeatable upgrade for existing MySQL volumes. Legacy cart rows remain intact. */
@Component
public class SizeSchema {
    private final JdbcTemplate jdbc;
    public SizeSchema(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @PostConstruct
    void migrate() {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS gio_hang_kich_co (
              tai_khoan_id BIGINT NOT NULL,
              san_pham_id INT NOT NULL,
              kich_co VARCHAR(16) NOT NULL,
              so_luong INT NOT NULL,
              PRIMARY KEY(tai_khoan_id,san_pham_id,kich_co),
              FOREIGN KEY(tai_khoan_id) REFERENCES tai_khoan(tai_khoan_id),
              FOREIGN KEY(san_pham_id) REFERENCES san_pham(san_pham_id),
              CHECK(so_luong BETWEEN 1 AND 99)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='chi_tiet_don_hang' AND COLUMN_NAME='kich_co'", Integer.class);
        if (count != null && count == 0)
            jdbc.execute("ALTER TABLE chi_tiet_don_hang ADD COLUMN kich_co VARCHAR(16) NOT NULL DEFAULT ''");
    }
}
