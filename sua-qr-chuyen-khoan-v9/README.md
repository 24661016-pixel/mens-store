# MENS STORE — V9: Hiện mã QR ngân hàng ngay sau khi đặt hàng

## Vì sao QR trong ảnh bị lỗi?

Trang xác nhận đã đặt thành công, chọn `CHUYEN_KHOAN`, hiển thị đủ ngân hàng, số tài khoản, số tiền và mã đơn, nhưng ảnh QR bị hỏng vì mã cũ yêu cầu trình duyệt tải ảnh SVG từ `img.vietqr.io`. Nếu host ảnh bị chặn hoặc không phản hồi, QR không hiện. Bản này không khẳng định đó là nguyên nhân mạng duy nhất, nhưng **loại bỏ phụ thuộc đó**.

## Kết quả V9

Khi khách chọn **Chuyển khoản** ở `/dat-hang` và bấm **Đặt hàng / Xác nhận**, hệ thống tạo đơn theo quy trình hiện có. Trang xác nhận ngay sau đó gọi `BankTransferService.createQrUrl(order.total(), order.code())`; V9 thay đường dẫn ảnh Internet bằng **mã QR VietQR tạo tại chính máy chủ**, nhúng vào trang bằng `data:image/svg+xml;base64,...`. Không cần mở app bên ngoài để tạo ảnh, không cần API key và không cần bộ nhớ QR cố định.

Mã QR chứa **BIN ngân hàng, số tài khoản nhận, số tiền từ đơn đã lưu, mã đơn để đối chiếu**. Bộ tạo chuỗi tuân theo TLV NAPAS247 (GUID `A000000727`, `QRIBFTTA`, VND `704`, CRC-16/CCITT-FALSE). Chỉ phần tạo ảnh của `BankTransferService` được thay đổi; trang thành công đang có `th:src="${qrUrl}"` vẫn hoạt động. Trường hợp khách không đăng nhập cũng dùng được **nếu trang thành công dành cho khách vãng lai lấy `qrUrl` từ cùng BankTransferService**. Không thay URL tra cứu đơn, quyền truy cập, trạng thái COD, trạng thái thanh toán, tiền hàng, tài khoản ngân hàng hay MySQL.

**Quan trọng:** Quét được QR không có nghĩa đã chuyển tiền. Đơn chuyển khoản **chờ đối soát** cho đến khi Admin xác nhận tiền đã nhận. Trước khi cho khách dùng thật, kiểm tra trên ứng dụng ngân hàng: *tên người nhận thực, số tài khoản, số tiền, mã đơn*. Tên chủ tài khoản phải trùng với ngân hàng; không dựa vào chuỗi tên hiển thị trên web nếu chưa xác minh. Nếu có sai lệch, dừng nhận tiền, sửa cấu hình ngân hàng. Không gửi mật khẩu, OTP hoặc `.env`.

## Cài tại Terminal của chính Codespaces

Repository GitHub lưu mã nguồn nâng cấp, **không đồng nghĩa đã sửa website đang chạy**. Chỉ chạy các lệnh sau trong **Terminal Codespaces** nơi dự án đang được build.

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:sua-qr-chuyen-khoan-v9/mens-vietqr-local-v9.zip > /tmp/mens-vietqr-local-v9.zip
mkdir -p /tmp/mens-vietqr-local-v9
unzip -oq /tmp/mens-vietqr-local-v9.zip -d /tmp/mens-vietqr-local-v9
python3 /tmp/mens-vietqr-local-v9/install.py /workspaces/mens-store/mens-store --check
```

Chỉ khi có `CHECK OK`, website và MySQL hoạt động bình thường, tiến hành:

```bash
python3 /tmp/mens-vietqr-local-v9/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ khi BUILD SUCCESS và MySQL healthy:
docker compose build web
docker compose up -d --no-build web
```

`--apply` tạo backup mã nguồn trong `$HOME/mens-vietqr-v9-backup-*` và không tự tạo đơn hàng, không cập nhật database. Bổ sung thư viện Maven `com.google.zxing:core:3.5.3` để sinh QR ngay trên máy chủ. Lần build đầu cần Maven tải phụ thuộc này.

## Kiểm thử sau khi triển khai

1. Mở một đơn **chuyển khoản đang chờ đối soát** thuộc chính tài khoản, hoặc tạo đơn kiểm thử hợp lệ trong môi trường thử nghiệm. Chưa cần chuyển tiền thật.
2. Trang **Đặt hàng thành công** phải xuất hiện QR ngay dưới phần “Chuyển khoản cho đơn này”, không còn ảnh hỏng. Kiểm tra DOM: `<img src="data:image/svg+xml;base64,...">` thay vì `https://img.vietqr.io/...`.
3. Dùng ứng dụng ngân hàng quét mã và xác minh người nhận, số tiền, nội dung mã đơn — **hủy trước bước chuyển tiền** khi thử giao diện.
4. Mở lại trang đơn hàng; QR có cùng nội dung. Đơn vẫn ở **Chờ đối soát chuyển khoản** cho đến khi Admin xác minh nhận tiền.
5. Kiểm tra COD không có QR, đơn đã hủy không khuyến khích chuyển khoản, và luồng khách vãng lai khi có.

Nếu ảnh vẫn không xuất hiện và DevTools cho biết bị `Content-Security-Policy` chặn `data:` trong `img-src`, cần điều chỉnh chính sách CSP có kiểm soát; **không tắt toàn bộ CSP**. Nếu `--check` báo khác phiên bản, dừng và gửi kết quả, không ép chạy.

## Hoàn tác

```bash
python3 /tmp/mens-vietqr-local-v9/rollback.py '<DUONG_DAN_BACKUP_DUOC_IN_RA>' --check
python3 /tmp/mens-vietqr-local-v9/rollback.py '<DUONG_DAN_BACKUP_DUOC_IN_RA>' --apply
```

Nếu Docker còn lỗi `RWLayer ... unexpectedly nil` hoặc `lease ... not found`, không build lại web và không xóa Docker volume/MySQL. V9 không cần thay đổi SQL hay dữ liệu đơn hàng.

## Kiểm thử đã thực hiện

- Java 21 với các stub phù hợp chữ ký ZXing/Spring, kiểm tra `BankTransferService.createQrUrl` trả `data:image/svg+xml;base64,...`.
- So khớp hai giá trị CRC test-vector NAPAS đã được công bố; tạo mã QR của mẫu thử và giải mã lại bằng OpenCV.
- Bộ cài `--check`, `--apply`, chạy lại không trùng, bảo toàn sửa đổi V8 và từ chối ghi đè QR tùy chỉnh.
- **Chưa kiểm thử Maven thực với ZXing trong Codespaces, chưa kiểm chứng giao diện trên website đang chạy hoặc ứng dụng ngân hàng thật.**

Nguồn cấu trúc mã: tài liệu *Quy định về định dạng mã VietQR* và [VietQR Quick Link](https://www.vietqr.io/qr-dong). Không phụ thuộc API VietQR cũ sắp ngừng hoạt động.
