# MENS STORE — Quản trị đơn hàng theo trạng thái

Bản nâng cấp tách khu quản lý đơn hàng khỏi dashboard và biến 5 chỉ số Chờ xác nhận, Đã xác nhận, Đang giao hàng, Hoàn tất, Đã hủy thành liên kết mở đúng danh sách.

## Tính năng
- Trang `/quan-tri/don-hang` có 6 tab: Tất cả / Chờ xác nhận / Đã xác nhận / Đang giao hàng / Hoàn tất / Đã hủy.
- Tìm kiếm mã đơn, số điện thoại hoặc tên người nhận; sắp xếp đơn mới nhất; phân trang 25 đơn/trang.
- Mỗi đơn có nút Xem / xử lý đi tới `/quan-tri/don-hang/{id}` hiện có.
- Thêm Quản lý đơn hàng vào menu Admin.
- Trên dashboard, số đếm vẫn theo kỳ lọc báo cáo; trang quản lý hiển thị các đơn **toàn thời gian** theo trạng thái.
- SQL chỉ đọc có tham số, kiểm tra cấu hình bảo vệ `ROLE_ADMIN`. Không chỉnh dữ liệu, MySQL, .env, Docker, thanh toán hay điểm thưởng.

## Cài đặt trong Codespaces

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:cap-nhat-admin-don-hang/apply.py.gz > /tmp/mens-admin-quick.py.gz
gzip -dc /tmp/mens-admin-quick.py.gz > /tmp/mens-admin-quick.py
python3 /tmp/mens-admin-quick.py /workspaces/mens-store/mens-store --check
python3 /tmp/mens-admin-quick.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chi sau khi BUILD SUCCESS:
docker compose up -d --build web
```

## An toàn và kiểm thử
Script sao lưu dashboard.html/nav.html, thêm controller/view/css mới, không ghi đè file mới nếu đã có nội dung khác, có thể chạy lại. `--check` không ghi file. Nếu cấu trúc dashboard không khớp, thiếu bảo vệ ADMIN, hoặc URL quản lý đã bị chiếm, script dừng trước khi ghi.

Đã đạt: cú pháp Python; bộ kiểm thử không sửa file khi check; lặp idempotent; sao lưu, nhận dạng nhầm phiên bản, ngăn route collision; biên dịch Java 21 lớp controller qua Spring/JDBC stubs; kiểm thử lọc từng trạng thái, tìm số điện thoại, truy vấn tham số, phân trang, xử lý input lạ với JDBC mô phỏng.

Chưa kiểm thử Maven/Spring Boot/MySQL/Thymeleaf thực trên Codespace của người dùng. Cần chạy `mvn -DskipTests compile`, sau đó mở trang admin và kiểm tra thao tác thực tế.

Ghi chú: không chạy `docker compose down -v`; không cần thay đổi DB.
