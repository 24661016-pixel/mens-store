# Sửa lỗi HTTP 500 ở trang Xem / xử lý đơn hàng MENS STORE

## Vấn đề
Trang `/quan-tri/don-hang/{id}/xu-ly` báo Whitelabel HTTP 500. Trong bản cũ, controller tải `MensCustomerCare.requests` trước khi dựng trang mà không cô lập lỗi; các module vận chuyển/chăm sóc thiếu bảng có thể làm sập trang. Đây là **nguyên nhân có khả năng**, cần xem log Spring Boot để xác định nguyên nhân thực tế.

## Phạm vi sửa
Thay đúng hai file controller và template chi tiết:
- `src/main/java/com/example/mens_store/controller/MensAdminOrderDetailController.java`
- `src/main/resources/templates/admin/mens-order-detail.html`

Truy vấn thông tin đơn trực tiếp từ `don_hang`, chi tiết từ `chi_tiet_don_hang`. Các bảng mở rộng vận chuyển/yêu cầu trả hàng không bắt buộc để xem/xác nhận đơn; lỗi được ghi log riêng. Giữ các nút chuyển trạng thái và xác nhận thanh toán theo POST hiện có với CSRF. Không sửa dữ liệu, trạng thái, tồn kho, điểm, SQL hay các lớp nghiệp vụ.

## Áp dụng Codespaces

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:sua-loi-admin-chi-tiet/hotfix-admin-detail.zip > /tmp/hotfix-admin-detail.zip
mkdir -p /tmp/hotfix-admin-detail
unzip -oq /tmp/hotfix-admin-detail.zip -d /tmp/hotfix-admin-detail
python3 /tmp/hotfix-admin-detail/install.py /workspaces/mens-store/mens-store --check
# Chỉ áp dụng sau khi KIỂM TRA THÀNH CÔNG
python3 /tmp/hotfix-admin-detail/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ khi BUILD SUCCESS
docker compose up -d --build web
```

Script kiểm tra SHA-256 file đích để từ chối ghi đè bản tùy chỉnh, chạy lại không trùng và tự sao lưu hai file cũ vào HOME.

## Nếu vẫn HTTP 500
```bash
docker compose logs --no-color --tail=220 web > /tmp/mens-admin-runtime.log 2>&1
grep -n -E -A 16 -B 4 'MENS-ADMIN|Caused by:|TemplateInputException|TemplateProcessingException|SQLSyntaxErrorException|ERROR' /tmp/mens-admin-runtime.log | tail -n 110
```
Che số điện thoại, cookie, token, mật khẩu hay thông tin ngân hàng trước khi chia sẻ log.

## Kiểm thử
Đạt kiểm tra `javac --release 21` với thư viện Spring/JDBC mô phỏng, hành vi khi bảng mở rộng thiếu/có, mã đơn không tồn tại, lỗi DB gốc, parser HTML, mẫu form CSRF, bước `--check`, `--apply`, chạy lại và từ chối ghi đè. **Chưa** kiểm thử trên Maven, Docker/MySQL/Thymeleaf thực tế của Codespace; không khẳng định lỗi 500 đã hết khi chưa có stack trace và kết quả chạy thực tế.
