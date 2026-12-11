# MENS STORE — Rút gọn chọn size trong trang chi tiết sản phẩm

Ảnh người dùng đang xem là **trang chi tiết sản phẩm** (bảng size quần 28-36), không phải `/gio-hang`. Bản sửa giỏ hàng trước đó chỉ tác động `cart.html`, vì vậy trang trong ảnh không thay đổi.

Bản này sửa đúng `detail.html` bằng cách nạp CSS/JS mới. JavaScript phát hiện bảng số đo có cột Chọn size + Vòng eo / Vòng mông, tạo các nút chọn size tương ứng; chọn nút sẽ chọn chính radio trong biểu mẫu hiện có. Bảng số đo dài được thu gọn dưới mục 'Xem bảng số đo và cách chọn size', có thể mở lại. Không thêm màu hay tồn kho giả, không thay giỏ hàng hay xử lý backend.

## Cài từ Codespaces Terminal
```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:nang-cap-chon-size-trang-san-pham/mens-detail-compact.zip > /tmp/mens-detail-compact.zip
mkdir -p /tmp/mens-detail-compact
unzip -oq /tmp/mens-detail-compact.zip -d /tmp/mens-detail-compact
python3 /tmp/mens-detail-compact/install.py /workspaces/mens-store/mens-store --check
```

Nếu `CHECK OK`, chạy:
```bash
python3 /tmp/mens-detail-compact/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ khi BUILD SUCCESS và MySQL đang chạy ổn định:
docker compose build web && docker compose up -d --no-build web
```

Tải lại trang chi tiết có bảng size dài bằng Ctrl+F5. Trên trang sẽ hiện chip 28-36 và nút thu gọn bảng số đo. Bấm size rồi Thêm vào giỏ / Mua ngay và xác nhận size đúng trong giỏ.

Đã kiểm tra cú pháp JavaScript, Python, preflight, cài đặt, chạy lặp, sao lưu và giữ nguyên form. Không sửa Java/SQL. Chưa thực thi trên Codespace của người dùng vì connector GitHub không hỗ trợ Terminal, và chưa kiểm thử Thymeleaf thực tế. Nếu `--check` không nhận diện trang thì dừng, không ép cài. Khi Docker còn lỗi `RWLayer` hoặc `lease not found`, hãy xử lý Docker trước khi build.