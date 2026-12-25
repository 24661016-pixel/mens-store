-- MENS STORE: stock by size. Additive migration, no backfill and no destructive updates.
-- Existing san_pham.so_luong_ton is preserved; Admin allocates it to sizes explicitly.
CREATE TABLE IF NOT EXISTS mens_size_stock (
  san_pham_id INT NOT NULL,
  size_code VARCHAR(24) NOT NULL,
  quantity INT NOT NULL DEFAULT 0,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (san_pham_id, size_code),
  CONSTRAINT fk_mens_size_stock_product FOREIGN KEY (san_pham_id)
    REFERENCES san_pham(san_pham_id),
  CONSTRAINT chk_mens_size_stock_qty CHECK (quantity >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS mens_size_reservation (
  don_hang_id BIGINT NOT NULL,
  san_pham_id INT NOT NULL,
  size_code VARCHAR(24) NOT NULL,
  quantity INT NOT NULL,
  restored TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (don_hang_id, san_pham_id, size_code),
  CONSTRAINT fk_mens_size_reserved_order FOREIGN KEY (don_hang_id)
    REFERENCES don_hang(don_hang_id),
  CONSTRAINT fk_mens_size_reserved_product FOREIGN KEY (san_pham_id)
    REFERENCES san_pham(san_pham_id),
  CONSTRAINT chk_mens_size_reserved_qty CHECK (quantity > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS mens_size_stock_audit (
  audit_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  san_pham_id INT NOT NULL,
  size_code VARCHAR(24) NOT NULL,
  before_qty INT NOT NULL,
  after_qty INT NOT NULL,
  reason VARCHAR(255) NOT NULL,
  changed_by VARCHAR(120) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_mens_size_stock_audit_product (san_pham_id, created_at),
  CONSTRAINT fk_mens_size_audit_product FOREIGN KEY (san_pham_id)
    REFERENCES san_pham(san_pham_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
