package com.example.mens_store.config;

import java.security.SecureRandom;
import java.util.HexFormat;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Additive migration only: never drops old order, customer or cart data. */
@Component
public class MensCommerceSchema implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    public MensCommerceSchema(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override public void run(ApplicationArguments ignored) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS mens_tracking_secret (
              id INT PRIMARY KEY, secret_hex CHAR(64) NOT NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        byte[] secret = new byte[32];
        new SecureRandom().nextBytes(secret);
        jdbc.update("INSERT IGNORE INTO mens_tracking_secret(id,secret_hex) VALUES (1,?)",
            HexFormat.of().formatHex(secret));
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS mens_order_shipping (
              order_id BIGINT PRIMARY KEY,
              eta_at DATETIME NULL,
              carrier VARCHAR(100) NULL,
              carrier_tracking VARCHAR(100) NULL,
              updated_at DATETIME NOT NULL,
              INDEX idx_mens_eta(eta_at)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS mens_order_events (
              id BIGINT AUTO_INCREMENT PRIMARY KEY,
              order_id BIGINT NOT NULL,
              event_type VARCHAR(40) NOT NULL,
              happened_at DATETIME NOT NULL,
              message VARCHAR(255) NULL,
              INDEX idx_mens_order_events(order_id, id)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS mens_points_wallet (
              account_id BIGINT PRIMARY KEY,
              points_balance BIGINT NOT NULL DEFAULT 0,
              CHECK(points_balance >= 0)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS mens_points_ledger (
              id BIGINT AUTO_INCREMENT PRIMARY KEY,
              account_id BIGINT NOT NULL,
              order_id BIGINT NOT NULL,
              event_type VARCHAR(20) NOT NULL,
              delta BIGINT NOT NULL,
              created_at DATETIME NOT NULL,
              UNIQUE KEY uq_mens_points_order_type(order_id, event_type),
              INDEX idx_mens_points_account(account_id, id)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS mens_points_discount (
              order_id BIGINT PRIMARY KEY,
              account_id BIGINT NOT NULL,
              points_used BIGINT NOT NULL,
              discount_vnd BIGINT NOT NULL,
              created_at DATETIME NOT NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
    }
}
