package com.example.mens_store.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Additive, re-runnable schema. Never modifies existing commerce, orders or users. */
@Component
public class MensCareSchema implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    public MensCareSchema(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Override public void run(ApplicationArguments args) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS mens_care_requests (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                order_id BIGINT NOT NULL,
                kind VARCHAR(16) NOT NULL,
                reason VARCHAR(32) NOT NULL,
                details VARCHAR(500) NULL,
                admin_note VARCHAR(500) NULL,
                status VARCHAR(24) NOT NULL DEFAULT 'MOI',
                created_at DATETIME NOT NULL,
                processed_at DATETIME NULL,
                UNIQUE KEY uq_mens_care_order_kind(order_id,kind),
                INDEX ix_mens_care_status(status,created_at)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS mens_product_reviews (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                order_id BIGINT NOT NULL,
                product_id INT NOT NULL,
                account_id BIGINT NULL,
                rating INT NOT NULL,
                comment_text VARCHAR(1000) NOT NULL,
                visible TINYINT(1) NOT NULL DEFAULT 0,
                created_at DATETIME NOT NULL,
                UNIQUE KEY uq_mens_review_order_product(order_id,product_id),
                INDEX ix_mens_review_product(product_id,visible,created_at),
                CHECK (rating BETWEEN 1 AND 5)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS mens_customer_avatars (
                account_id BIGINT PRIMARY KEY,
                png_bytes MEDIUMBLOB NOT NULL,
                updated_at DATETIME NOT NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
    }
}
