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
            CREATE TABLE IF NOT EXISTS ms_order_refunds(
              request_id BIGINT PRIMARY KEY,
              order_id BIGINT NOT NULL UNIQUE,
              amount BIGINT NOT NULL,
              method VARCHAR(20) NOT NULL,
              refunded_at DATETIME NOT NULL,
              recorded_at DATETIME NOT NULL,
              recorded_by VARCHAR(255) NOT NULL,
              INDEX ix_refunded_at(refunded_at),
              CHECK (amount > 0),
              CHECK (method IN ('CASH','BANK'))
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        db.execute("""
            CREATE TABLE IF NOT EXISTS ms_purchases(
              id BIGINT AUTO_INCREMENT PRIMARY KEY, token CHAR(36) NOT NULL UNIQUE,
              purchased_on DATE NOT NULL, supplier VARCHAR(120) NOT NULL, invoice_ref VARCHAR(64),
              memo VARCHAR(255) NOT NULL, repriced BOOLEAN NOT NULL,
              recorded_at DATETIME NOT NULL, recorded_by VARCHAR(255) NOT NULL,
              UNIQUE KEY uq_supplier_invoice(supplier,invoice_ref), INDEX ix_purchase_day(purchased_on,id)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        db.execute("""
            CREATE TABLE IF NOT EXISTS ms_purchase_items(
              id BIGINT AUTO_INCREMENT PRIMARY KEY, purchase_id BIGINT NOT NULL, product_id INT NOT NULL,
              sku VARCHAR(64) NOT NULL, product_name VARCHAR(255) NOT NULL, size_code VARCHAR(24) NOT NULL,
              units INT NOT NULL, unit_base BIGINT NOT NULL, tax_rate DECIMAL(5,2) NOT NULL, unit_sale BIGINT NOT NULL,
              FOREIGN KEY(purchase_id) REFERENCES ms_purchases(id),
              UNIQUE KEY uq_purchase_size(purchase_id,product_id,size_code), INDEX ix_purchase_product(product_id),
              CHECK(units>0),CHECK(unit_base>=0),CHECK(unit_sale>0),CHECK(tax_rate BETWEEN 0 AND 100)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
        db.execute("""
            CREATE TABLE IF NOT EXISTS ms_contact(
              id BIGINT AUTO_INCREMENT PRIMARY KEY, sender VARCHAR(100) NOT NULL, email VARCHAR(190) NOT NULL,
              body VARCHAR(1500) NOT NULL, sent_at DATETIME NOT NULL, state VARCHAR(12) NOT NULL)
            """);
    }
}
