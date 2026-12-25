package com.example.mens_store.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Independent, additive configuration: no existing orders or carrier data are changed on startup. */
@Component
public final class MensAutoShippingSchema implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public MensAutoShippingSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS mens_auto_shipping_policy (
                id INT PRIMARY KEY,
                provider VARCHAR(24) NOT NULL DEFAULT 'NONE',
                enabled BOOLEAN NOT NULL DEFAULT FALSE,
                updated_at DATETIME NOT NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        jdbc.update("INSERT IGNORE INTO mens_auto_shipping_policy (id,provider,enabled,updated_at) VALUES(1,'NONE',0,NOW())");
    }
}
