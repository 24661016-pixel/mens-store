# MENS STORE · Hướng dẫn trình bày

## Khởi động và dữ liệu

Dùng Java 21, Spring Boot 3.4.5, MySQL 8 và Docker Compose. Từ thư mục có pom.xml, chạy **docker compose up -d --build**. Mở cổng 8080. Giữ nguyên tệp .env đang dùng. Cơ sở dữ liệu mới được cấp bảng từ sql/mens_store.sql. CatalogSeed chạy data.sql một lần khi danh mục, sản phẩm và đơn đều trống. Số lượng mẫu được chia theo size và tổng tồn vẫn giữ nguyên. Với cơ sở dữ liệu có sẵn, không nạp lại SQL và không xóa volume.

## Demo 6 phút

1. Trong 90 giây đầu, đăng ký và đăng nhập bằng email. Chỉnh thông tin, mở Sản phẩm, chuyển trang, lọc danh mục và giá, chọn size từ trang chi tiết rồi mở sản phẩm liên quan.
2. Trong phút tiếp theo, đặt một đơn COD trên dữ liệu thử. Mở lịch sử, gửi liên hệ và chỉ ra lỗi email ngay trên form.
3. Trong 90 giây tiếp theo, mở Admin ở phiên riêng. Tạo và sửa sản phẩm thử, tải ảnh, ngừng kinh doanh, xử lý liên hệ, cập nhật đơn và xem lại trạng thái phía khách.
4. Trong phút thứ năm, mở Báo cáo AI. Bấm Tạo báo cáo AI nội bộ. So sánh hai kỳ 30 ngày, xem nhóm sản phẩm và mở lại báo cáo. Doanh thu thuần ghi thu đơn hoàn tất đã thanh toán theo ngày đặt và trừ tiền hoàn theo ngày hoàn. Thẻ tổng quan dùng toàn bộ lịch sử. Biểu đồ dùng sáu tháng đã khép lại.
5. Phút cuối, nhập mens-store.postman_collection.json vào Postman, đặt baseUrl và hai biến cục bộ adminLogin, adminPassword. Chạy theo thứ tự trên máy thử. Collection tạo, sửa và ẩn sản phẩm thử. Không lưu mật khẩu trong Git.

## Khi giảng viên hỏi

- Với MVC, ShopController nhận điều kiện lọc, CollectionService dựng Pageable và Sort, ItemJpaRepository đọc dữ liệu, products.html hiển thị kết quả. Tập đổi số mẫu mỗi trang và xác định ảnh hưởng đến Admin.
- Với đơn hàng, CheckoutController chuyển yêu cầu cho OrderService.place có @Transactional. OrderRepository ghi đơn và chi tiết. Khi có ngoại lệ runtime thoát khỏi giao dịch, Spring hoàn tác các thay đổi. CustomerOrderController đọc lại đơn theo chủ sở hữu.
- Với Repository và DTO, ItemApiController nhận ItemInput và trả Product. ItemApiErrors xử lý lỗi JSON. StorefrontErrors xử lý lỗi dùng chung.
- K-means trong StoreIntelligence chuẩn hóa số lượng bán và hàng tồn, lặp bước gán cụm và tính trung tâm. Mô hình không có nhãn, tối đa ba cụm. Nếu chưa bán được hàng thì chỉ có tồn kho để phân nhóm. Không tự quyết định nhập hàng. Chế độ trực tuyến là tùy chọn.
- Đổi mật khẩu yêu cầu mật khẩu hiện tại. BCrypt băm mật khẩu một chiều. Mật khẩu mới làm hết hiệu lực các phiên cũ và mã đặt lại mật khẩu.
