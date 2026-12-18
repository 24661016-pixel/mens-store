# MENS STORE — Thanh toán chuyển khoản ngân hàng (V8)

Mã MENS STORE 2.1.1 đã có **COD** và **CHUYEN_KHOAN + VietQR**, nhưng tùy chọn chuyển khoản bị vô hiệu nếu chưa cấu hình đủ ngân hàng nhận tiền. Công cụ này kích hoạt cấu hình nhận tiền **đúng tài khoản của chủ shop** — không bịa số tài khoản, không lưu mật khẩu/OTP.

## Luồng của khách hàng

1. Vào `/dat-hang`, chọn **Chuyển khoản bằng mã QR** thay cho COD.
2. Hệ thống tạo đơn với tổng tiền **tính từ server/MySQL**. Đơn chuyển khoản có trạng thái `CHO_KIEM_TRA`.
3. Mở trang chi tiết đơn hàng, khách thấy ảnh **VietQR** có số tiền và mã đơn, tên ngân hàng, tài khoản và chủ tài khoản.
4. Sau khi tiền thực sự xuất hiện ở sao kê, **chỉ Admin** dùng `/quan-tri/don-hang/{id}` để xác nhận đã thu tiền. Việc quét QR hoặc đặt đơn không tự động đánh dấu **đã thanh toán**.

Tài liệu Quick Link VietQR: https://www.vietqr.io/qr-dong. Ảnh QR dùng dịch vụ bên thứ ba, truyền ngân hàng, số tài khoản, số tiền và mã đơn cho bên tạo ảnh.

## Kích hoạt tại Codespaces

Chạy ở Terminal của đúng Codespace, **không dán vào file Java**:

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:thanh-toan-chuyen-khoan-v8/configure_bank.py > /tmp/configure-bank-mens.py
cd /workspaces/mens-store/mens-store
python3 /tmp/configure-bank-mens.py . --check
```

Khi `--check` báo **CHUA KICH HOAT CHUYEN KHOAN**, nhập tài khoản thực tế:

```bash
python3 /tmp/configure-bank-mens.py . --configure
python3 /tmp/configure-bank-mens.py . --check
```

Script hỏi **BIN 6 số**, **tên ngân hàng**, **số tài khoản thụ hưởng** và **tên chủ tài khoản** rồi yêu cầu xác nhận `DONG Y` trước khi ghi `.env`. Tự sao lưu `.env`, không hiển thị mật khẩu.

**Lưu ý:** ZIP mã gốc có sẵn số tài khoản mặc định `1069811696` **chưa được người dùng xác nhận**. Không sử dụng số này. Chỉ nhập tài khoản mà chủ shop đã tự kiểm tra. Bộ vá V8 toàn phần đi kèm trong tệp ZIP bàn giao ở chat còn loại bỏ mặc định này khỏi mã nguồn và file cấu hình mẫu.

## Sau khi đã cấu hình

Xác nhận Docker và MySQL hoạt động, sao lưu database (đặc biệt sau lỗi `RWLayer/lease not found` đã từng xảy ra), rồi khởi động lại dịch vụ web để nạp cấu hình:

```bash
cd /workspaces/mens-store/mens-store
docker compose ps -a
# Chi khi MySQL Up (healthy) va Docker khong con loi storage:
docker compose up -d --no-deps --force-recreate web
```

Truy cập trang `/dat-hang`. Tùy chọn **Chuyển khoản** phải có thể chọn. Đặt một đơn **thử nghiệm** và kiểm tra số tiền, tên người nhận, số tài khoản, nội dung chuyển khoản và hình QR trước khi cho khách thanh toán thật. Mở ứng dụng ngân hàng để kiểm tra thông tin, **không cần chuyển tiền thật chỉ để thử QR**.

## Giới hạn và bảo vệ

- Code trên GitHub **không tự triển khai** vào Codespace đang chạy. Công cụ connector GitHub chỉ sửa repository.
- Script không thay đổi SQL, lịch sử đơn hàng, mã trừ kho, mật khẩu hoặc OTP.
- Nếu mã nguồn Codespace không còn có `BankTransferService` hoặc ô chọn `CHUYEN_KHOAN` thì script từ chối. Cần đối chiếu bản đang chạy, không ép thay nguyên mã gốc.
- Luồng khách vãng lai từng được nâng cấp riêng; phải xác minh **đường tra cứu đơn vãng lai** cũng hiện QR, không mặc định sử dụng trang chi tiết đơn yêu cầu đăng nhập.
- Bản này hỗ trợ **chuyển khoản thủ công**. Xác thực tự động đòi hỏi tích hợp provider sao kê/webhook ngân hàng có chữ ký và chống xử lý trùng.
- Không chạy `docker compose down -v`, `docker volume prune`; không gửi file `.env` cho người khác.

Mã nguồn ZIP đầy đủ V8 bao gồm `install.py`, `configure_bank.py`, `rollback.py`, `TEST_REPORT.md` và kiểm thử 7/7 đạt trên bản tham chiếu. Bản thử **chưa** chạy trên MySQL/Codespace thực tế.
