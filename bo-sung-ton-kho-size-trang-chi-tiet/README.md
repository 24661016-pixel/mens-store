# MENS STORE — Hiển thị tồn kho THẬT ngay dưới từng size ở trang chi tiết

Ảnh chụp /san-pham/8 ngày 11/12/2026: hiện tổng 31 chiếc nhưng chưa có số lượng S/M/L/XL/XXL. Bản vá trước sửa trang /gio-hang, nên không ảnh hưởng trang chi tiết. Bản này sửa đúng `detail.html`, giữ nút chọn size và dữ liệu đặt hàng hiện có.

**Chức năng:** REST GET `/san-pham/{id}/ton-kho-thuc-te` đọc trực tiếp MySQL `san_pham.so_luong_ton` và bảng `mens_size_stock` nếu đã phân bổ. Giao diện gắn nhãn `Còn N`/`Hết hàng` dưới từng size, disable size 0, giới hạn số lượng và có nút Làm mới. Không dùng dữ liệu demo. Nếu chưa có bản ghi từng size, hiển thị `Chưa phân bổ`, không tự chia 31 sản phẩm thành size giả. Admin cần vào `/quan-tri/ton-kho-size/8` để phân bổ số lượng thực tế. Không sửa database, order, security, payment hoặc giỏ hàng.

## Cài đặt vào Codespaces (Terminal, không dán vào file Java)

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:bo-sung-ton-kho-size-trang-chi-tiet/mens-detail-live-stock.zip > /tmp/mens-detail-live-stock.zip
mkdir -p /tmp/mens-detail-live-stock
unzip -oq /tmp/mens-detail-live-stock.zip -d /tmp/mens-detail-live-stock
python3 /tmp/mens-detail-live-stock/install.py /workspaces/mens-store/mens-store --check
```

Chỉ nếu `CHECK OK`:
```bash
python3 /tmp/mens-detail-live-stock/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ sau BUILD SUCCESS và Docker/MySQL hoạt động:
docker compose build web && docker compose up -d --no-build web
```

Mở `/san-pham/8` và Ctrl+F5; xem `/san-pham/8/ton-kho-thuc-te` để kiểm tra JSON `managed`, `sizes` và `consistent`. Nếu `managed=false` thì cần Admin phân bổ tồn từng size, không thể hiện số liệu thực nếu chỉ có tổng.

Bộ cài --check/--apply sao lưu vào HOME, có rollback.py, từ chối xung đột. Đã kiểm thử Java 21 (Spring/JDBC stub), JS node --check, Python syntax, preflight/apply/idempotence/rollback và giữ file tùy chỉnh. **Chưa** thể chạy trực tiếp trong Codespaces của người dùng; Chromium headless thử nghiệm bị timeout. Nếu Docker còn `RWLayer` hoặc `lease not found`, sửa Docker trước, không xóa volume MySQL.
