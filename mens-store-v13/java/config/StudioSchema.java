package com.example.mens_store.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class StudioSchema implements CommandLineRunner {
    private final JdbcTemplate db;
    public StudioSchema(JdbcTemplate db){this.db=db;}
    @Override public void run(String... args){
        db.execute("""
            CREATE TABLE IF NOT EXISTS ms_admin_grant(
              tai_khoan_id BIGINT PRIMARY KEY,
              FOREIGN KEY(tai_khoan_id) REFERENCES tai_khoan(tai_khoan_id) ON DELETE CASCADE)
            """);
        db.execute("""
            CREATE TABLE IF NOT EXISTS ms_contact(
              id BIGINT AUTO_INCREMENT PRIMARY KEY, sender VARCHAR(100) NOT NULL, email VARCHAR(190) NOT NULL,
              body VARCHAR(1500) NOT NULL, sent_at DATETIME NOT NULL, state VARCHAR(12) NOT NULL)
            """);
    }
}
