# Sửa lỗi HTTP 500 - MensCommerce carrier/tracking null

Khi mở /quan-tri/don-hang/3/xu-ly, log báo `NullPointerException` tại `Objects.requireNonNull -> Optional.of`. Trong phiên bản MensCommerce được phát hành trước đây, `carrier(long)` và `trackingNumber(long)` gọi `jdbc.query(..., (rs,n)->rs.getString(1), id).stream().findFirst()`. Khi cột `carrier` hoặc `carrier_tracking` bằng SQL NULL, `Stream.findFirst()` phát sinh đúng lỗi này.

Bản vá chỉ sửa đúng hai phương thức tại `src/main/java/com/example/mens_store/service/MensCommerce.java`, thay mapper bằng `java.util.Objects.toString(rs.getString(1), "")` trước `findFirst()`. Không đụng cơ sở dữ liệu, thông tin khách hàng, OrderService, controller hoặc cấu hình đăng nhập.

Chạy trong **Terminal** Codespaces:

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:sua-loi-null-van-chuyen/mens-fix-null-shipping.py.gz > /tmp/mens-fix-null-shipping.py.gz
gzip -dc /tmp/mens-fix-null-shipping.py.gz > /tmp/mens-fix-null-shipping.py
python3 /tmp/mens-fix-null-shipping.py /workspaces/mens-store/mens-store --check
python3 /tmp/mens-fix-null-shipping.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ nếu BUILD SUCCESS:
docker compose up -d --build web
```

Script kiểm tra mẫu mã và từ chối chỉnh nếu khác phiên bản; lưu backup trong HOME; chạy lại không ghi trùng. Đã kiểm thử Python compile, bản vá trên MensCommerce gốc, tính idempotent và mô phỏng Java 21 tái hiện lỗi NPE rồi xác nhận cách xử lý null. Chưa trực tiếp build và kiểm tra trang web trên Codespaces của người dùng. Nếu vẫn có lỗi hãy lấy stack trace 15 dòng sau `java.lang.NullPointerException`, nhất là dòng có `com.example.mens_store`.

Khi đã mở được trang, việc cập nhật trạng thái đơn cần kiểm thử độc lập bằng nút xác nhận, ghi nhận trạng thái, thanh toán và tồn kho.
