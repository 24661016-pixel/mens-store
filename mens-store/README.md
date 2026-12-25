# MENS STORE · Bản cuối kỳ

## Chạy bản mới

1. Trong thư mục có pom.xml, sao chép .env.example thành .env nếu chưa có cấu hình riêng.
2. Đặt ba mật khẩu riêng cho MYSQL_ROOT_PASSWORD, MYSQL_PASSWORD và APP_ADMIN_PASSWORD. Giữ nguyên thông tin kết nối khi dùng lại MySQL cũ. Không đưa .env vào Git.
3. Chạy **docker compose up -d --build** và chờ web khởi động. Dùng cổng 8080, mở /dang-nhap để quản trị và /tai-khoan/dang-nhap cho khách hàng.
4. Tạo báo cáo tại /quan-tri/ai. K-means chạy cục bộ ngay cả khi AI_ENABLED=false. Biến này chỉ bật dịch vụ trực tuyến khi đã cấu hình nhà cung cấp. COD sẵn dùng. Chuyển khoản và đặt lại mật khẩu qua email cần cấu hình riêng.
5. Chạy **mvn test** với Java 21. Xem [hướng dẫn demo](DEMO.md) và [bộ Postman](mens-store.postman_collection.json).
