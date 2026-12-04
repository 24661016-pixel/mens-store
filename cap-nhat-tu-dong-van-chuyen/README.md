# MENS STORE — Tự tạo mã đơn, tự chọn đơn vị vận chuyển dự kiến

- Mã đơn MS + thời gian + UUID đã được sinh tự động trong OrderService, giữ nguyên mã hiện có.
- Trang /quan-tri/cau-hinh-van-chuyen cho phép Admin chọn GHN, GHTK, Viettel Post và bật/tắt gán hãng dự kiến.
- Bộ xử lý kiểm tra tối đa 100 đơn mỗi phút; chỉ áp dụng cho đơn DA_XAC_NHAN chưa có hãng và mã vận đơn. Không thay đổi đơn đang giao, hoàn tất, hủy hoặc đơn chưa xác nhận.
- Không ghi đè dữ liệu vận chuyển nhập tay. Ghi mốc ngày giờ và nhãn hãng '(dự kiến)' để không giả định đã đặt vận đơn thật.
- Chưa tích hợp API hãng vận chuyển (cần token, Shop ID, địa chỉ chuẩn hóa, trọng lượng/kích thước kiện).
- Chỉ thêm 4 lớp Java, một trang Thymeleaf và một liên kết menu; tạo một bảng cấu hình bằng CREATE TABLE IF NOT EXISTS, không sửa đơn hoặc mã đơn.

## Cài đặt trên Terminal Codespaces

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:cap-nhat-tu-dong-van-chuyen/mens-auto-shipping.zip > /tmp/mens-auto-shipping.zip
mkdir -p /tmp/mens-auto-shipping
unzip -oq /tmp/mens-auto-shipping.zip -d /tmp/mens-auto-shipping
python3 /tmp/mens-auto-shipping/install.py /workspaces/mens-store/mens-store --check
# Chỉ sau CHECK OK:
python3 /tmp/mens-auto-shipping/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ sau BUILD SUCCESS, sao lưu database và:
docker compose up -d --build web
```

Mở Admin → /quan-tri/cau-hinh-van-chuyen → chọn hãng → bật tự động → lưu.

Bản ZIP chứa README.md và TEST_REPORT.md giải thích cách vận hành và kiểm thử.
Đã chạy kiểm thử logic Java 21 qua thư viện Spring/JDBC mô phỏng, kiểm tra bộ cài, các điều kiện trạng thái, chống cập nhật lặp, chống ghi đè hãng/mã vận đơn, bảo vệ ROLE_ADMIN và HTML parser. **Chưa chạy Maven/MySQL/Docker thực tế trong Codespaces; chỉ đưa vào sử dụng sau khi kiểm thử thành công.**
