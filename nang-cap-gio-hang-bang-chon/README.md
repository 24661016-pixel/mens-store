# MENS STORE — Nâng cấp giỏ hàng dạng bảng chọn màu/size trên điện thoại

**Phạm vi bản V1:** Mở bảng chọn theo kiểu bottom sheet khi bấm sản phẩm trong giỏ; ảnh, tên, giá, màu của mẫu, size và tồn kho từng size. Bảng chọn đọc `GET /api/san-pham/{id}/ton-kho-size` của bộ tồn kho trước; nếu chưa có API, thông báo không có dữ liệu chứ không đưa số lượng ảo. Size hết hàng bị khóa, có bộ tăng/giảm và nút Mua ngay.

Lưu ý tính toàn vẹn: Hiện MENS STORE quản lý một màu theo mỗi mã sản phẩm; **không có** biến thể độc lập màu × size như sàn trong ảnh. Nút màu hiển thị màu hiện có của mẫu. Nếu khách đổi size khác size trong giỏ, chuyển đến trang sản phẩm để chọn đúng size, không tự ý thay dòng giỏ cũ. Nút Cập nhật chỉ gửi form cập nhật gốc khi giữ nguyên size; Mua ngay sử dụng form hiện có nếu có, không thì chuyển đến trang chi tiết sản phẩm để đặt mua. Không sửa Java, SQL, giỏ hàng backend, đăng nhập hay số lượng thật.

## Dùng trong Codespaces
```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:nang-cap-gio-hang-bang-chon/mens-cart-picker.zip > /tmp/mens-cart-picker.zip
mkdir -p /tmp/mens-cart-picker
unzip -oq /tmp/mens-cart-picker.zip -d /tmp/mens-cart-picker
python3 /tmp/mens-cart-picker/install.py /workspaces/mens-store/mens-store --check
```

Chỉ sau khi có `CHECK OK` và website/MySQL hoạt động:
```bash
python3 /tmp/mens-cart-picker/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ khi BUILD SUCCESS và db Up (healthy):
docker compose build web && docker compose up -d --no-deps --no-build web
```

Bản ZIP có README, install.py, rollback.py, TEST_REPORT.md, DEMO-gio-hang.html, CSS/JS. Có sao lưu khi sửa vào HOME. `--check` không thay đổi file, từ chối ghi đè asset đã sửa; mã lặp không tạo trùng. Đã kiểm thử cú pháp Python/Node, HTML parser, thử cài đặt/chạy lại/rollback bằng fixture ZIP MENS STORE 2.1.1, kiểm ZIP. Chưa kiểm thử trình duyệt thực tế (Chromium trong môi trường này timeout), Maven/Docker/MySQL trong Codespaces. Nếu Docker còn lỗi `RWLayer`/`lease not found`, không build hoặc chạy SQL; khôi phục hạ tầng và sao lưu trước.
