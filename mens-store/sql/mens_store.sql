-- MENS STORE: CSDL website bán quần áo nam.
-- Script tạo bảng và dữ liệu mẫu khi khởi tạo database mới.
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS danh_muc (
  danh_muc_id INT AUTO_INCREMENT PRIMARY KEY,
  ma_danh_muc VARCHAR(30) NOT NULL UNIQUE,
  ten_danh_muc VARCHAR(100) NOT NULL,
  mo_ta VARCHAR(255),
  thu_tu INT NOT NULL DEFAULT 0,
  trang_thai TINYINT(1) NOT NULL DEFAULT 1
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS san_pham (
  san_pham_id INT AUTO_INCREMENT PRIMARY KEY,
  ma_san_pham VARCHAR(30) NOT NULL UNIQUE,
  ten_san_pham VARCHAR(150) NOT NULL,
  danh_muc_id INT NOT NULL,
  mo_ta TEXT,
  thong_so TEXT,
  hinh_anh VARCHAR(255),
  gia_ban DECIMAL(12,0) NOT NULL,
  so_luong_ton INT NOT NULL DEFAULT 0,
  noi_bat TINYINT(1) NOT NULL DEFAULT 0,
  trang_thai TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_sp_dm FOREIGN KEY(danh_muc_id) REFERENCES danh_muc(danh_muc_id),
  INDEX idx_sp_danh_muc(danh_muc_id),
  INDEX idx_sp_trang_thai(trang_thai)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS tai_khoan (
  tai_khoan_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  ho_ten VARCHAR(120) NOT NULL,
  email VARCHAR(190) NOT NULL,
  so_dien_thoai VARCHAR(20) NOT NULL,
  dia_chi VARCHAR(255) NOT NULL DEFAULT '',
  ngay_sinh DATE NULL,
  mat_khau_version INT NOT NULL DEFAULT 0,
  mat_khau_hash VARCHAR(100) NOT NULL,
  trang_thai TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uq_tai_khoan_email(email),
  UNIQUE KEY uq_tai_khoan_phone(so_dien_thoai)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS khach_hang (
  khach_hang_id INT AUTO_INCREMENT PRIMARY KEY,
  ho_ten VARCHAR(120) NOT NULL,
  so_dien_thoai VARCHAR(20) NOT NULL,
  email VARCHAR(150),
  dia_chi VARCHAR(255) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS don_hang (
  don_hang_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  ma_don_hang VARCHAR(40) NOT NULL UNIQUE,
  tai_khoan_id BIGINT NULL,
  khach_hang_id INT NOT NULL,
  ten_nguoi_nhan VARCHAR(120) NOT NULL,
  sdt_nguoi_nhan VARCHAR(20) NOT NULL,
  dia_chi_giao_hang VARCHAR(255) NOT NULL,
  ghi_chu VARCHAR(500),
  tam_tinh DECIMAL(12,0) NOT NULL DEFAULT 0,
  phi_giao_hang DECIMAL(12,0) NOT NULL DEFAULT 0,
  tong_tien DECIMAL(12,0) NOT NULL DEFAULT 0,
  phuong_thuc_thanh_toan ENUM('COD','CHUYEN_KHOAN') NOT NULL DEFAULT 'COD',
  trang_thai_thanh_toan ENUM('CHUA_THANH_TOAN','CHO_KIEM_TRA','DA_THANH_TOAN') NOT NULL DEFAULT 'CHUA_THANH_TOAN',
  thoi_gian_thanh_toan DATETIME NULL,
  ma_giao_dich_ngan_hang VARCHAR(100) NULL,
  trang_thai ENUM('CHO_XAC_NHAN','DA_XAC_NHAN','DANG_GIAO','HOAN_TAT','DA_HUY') NOT NULL DEFAULT 'CHO_XAC_NHAN',
  thoi_gian_dat DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_dh_tk FOREIGN KEY(tai_khoan_id) REFERENCES tai_khoan(tai_khoan_id),
  INDEX idx_dh_tai_khoan(tai_khoan_id),
  CONSTRAINT fk_dh_kh FOREIGN KEY(khach_hang_id) REFERENCES khach_hang(khach_hang_id),
  INDEX idx_dh_thoi_gian(thoi_gian_dat),
  INDEX idx_dh_trang_thai(trang_thai)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS chi_tiet_don_hang (
  chi_tiet_don_hang_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  don_hang_id BIGINT NOT NULL,
  san_pham_id INT NOT NULL,
  ten_san_pham VARCHAR(150) NOT NULL,
  so_luong INT NOT NULL,
  don_gia DECIMAL(12,0) NOT NULL,
  thanh_tien DECIMAL(12,0) NOT NULL,
  CONSTRAINT fk_ct_dh FOREIGN KEY(don_hang_id) REFERENCES don_hang(don_hang_id),
  CONSTRAINT fk_ct_sp FOREIGN KEY(san_pham_id) REFERENCES san_pham(san_pham_id),
  INDEX idx_ct_dh(don_hang_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


CREATE TABLE IF NOT EXISTS gio_hang (
  tai_khoan_id BIGINT NOT NULL,
  san_pham_id INT NOT NULL,
  so_luong INT NOT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(tai_khoan_id, san_pham_id),
  FOREIGN KEY(tai_khoan_id) REFERENCES tai_khoan(tai_khoan_id),
  FOREIGN KEY(san_pham_id) REFERENCES san_pham(san_pham_id),
  CHECK(so_luong BETWEEN 1 AND 99)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS password_reset_tokens (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tai_khoan_id BIGINT NOT NULL,
  token_hash CHAR(64) NOT NULL UNIQUE,
  expires_at DATETIME NOT NULL,
  used_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY(tai_khoan_id) REFERENCES tai_khoan(tai_khoan_id),
  INDEX idx_reset_account(tai_khoan_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS binh_luan (
  binh_luan_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tai_khoan_id BIGINT NOT NULL,
  san_pham_id INT NOT NULL,
  noi_dung VARCHAR(1000) NOT NULL,
  trang_thai VARCHAR(20) NOT NULL DEFAULT 'CHO_DUYET',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY(tai_khoan_id) REFERENCES tai_khoan(tai_khoan_id),
  FOREIGN KEY(san_pham_id) REFERENCES san_pham(san_pham_id),
  INDEX idx_comment_product(san_pham_id, trang_thai)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS khuyen_mai (
  khuyen_mai_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  ma_khuyen_mai VARCHAR(30) NOT NULL UNIQUE,
  ten_khuyen_mai VARCHAR(120) NOT NULL,
  phan_tram_giam INT NOT NULL,
  bat_dau DATE NOT NULL,
  ket_thuc DATE NOT NULL,
  trang_thai TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CHECK(phan_tram_giam BETWEEN 1 AND 80),
  CHECK(ket_thuc >= bat_dau)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- CatalogSeed loads data.sql for a new empty shop.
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

CREATE OR REPLACE VIEW v_san_pham AS
SELECT sp.san_pham_id, sp.ma_san_pham, sp.ten_san_pham, dm.ten_danh_muc,
       sp.gia_ban, sp.so_luong_ton, sp.hinh_anh, sp.trang_thai
FROM san_pham sp JOIN danh_muc dm ON sp.danh_muc_id=dm.danh_muc_id;

CREATE OR REPLACE VIEW v_don_hang AS
SELECT dh.don_hang_id, dh.ma_don_hang, dh.ten_nguoi_nhan,
       dh.sdt_nguoi_nhan, dh.dia_chi_giao_hang, dh.tong_tien,
       dh.trang_thai, dh.thoi_gian_dat
FROM don_hang dh;
