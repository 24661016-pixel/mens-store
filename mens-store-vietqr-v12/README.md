# mens-store · Nội dung chuyển khoản theo tên khách (V12)

Bản nâng cấp dành cho website đã nhận được tiền bằng QR Vietcombank của V11. Tên cửa hàng trên trang đặt hàng, biên nhận và nhãn cửa hàng trong QR là `mens-store`. Tên người thụ hưởng do ngân hàng xác định theo số tài khoản. Bộ cài giữ nguyên tài khoản nhận tiền, tệp môi trường và dữ liệu đơn hàng.

## Cài trong Terminal Codespaces

```bash
cd /workspaces/mens-store &&
git fetch origin main &&
git show FETCH_HEAD:mens-store-vietqr-v12/run.sh | bash
```

Bộ cài chỉ áp dụng trên thư mục ứng dụng con `mens-store`. Nó chạy thử trong thư mục tạm, kiểm tra thiết lập Vietcombank, sao lưu các tệp nguồn cần thay đổi dưới thư mục cá nhân và chỉ build, tạo lại dịch vụ web. Nếu build lỗi, mã nguồn cũ được khôi phục. Nếu web đã tạo lại nhưng chưa sẵn sàng, kiểm tra `docker compose logs --tail=60 web` từ thư mục ứng dụng. Không cần chạy lại V11. Khi thấy `V12 OK`, tải lại trang đơn hàng.

## Quy tắc thanh toán

- Khách đăng nhập dùng họ tên của chủ tài khoản mua hàng gắn với đơn. Khách vãng lai dùng họ tên đã lưu khi đặt hàng. Nội dung không dựa trên phiên đăng nhập của người đang xem, tên đăng nhập, số điện thoại hay danh tính chủ tài khoản ngân hàng trả tiền.
- Tên viết hoa không dấu. Ví dụ `NGUYEN VAN AN CHUYEN TIEN CHO MENSTORE`. Giới hạn của chế độ mở rộng là 50 ký tự. Tên dài quá 25 ký tự được rút gọn, ưu tiên giữ tên gọi. Nếu tên không còn chữ Latin sau khi chuyển đổi, dùng KHACH. Tên tài khoản có thể thay đổi nếu khách cập nhật hồ sơ trước khi mở lại đơn.
- Nội dung trên trang và nút sao chép dùng cùng chuỗi với QR. Với QR theo tên, mã đơn nằm trong trường tham chiếu 62.05. Không đảm bảo ứng dụng ngân hàng chuyển trường này vào sao kê. Tên cửa hàng nằm tại 62.03, lời nhắn tại 62.08. QR được tạo tại máy chủ.
- Mô tả mở rộng vượt giới hạn 25 ký tự của một số trình đọc VietQR. Nếu ứng dụng ngân hàng từ chối mã, cắt nội dung hoặc không điền đúng, khách bấm **Không quét được? Dùng QR theo mã đơn**. Chế độ này khôi phục đúng định dạng của V11 và thay cả nội dung sao chép. Chỉ chuyển tiền một lần.
- Kiểm tra số tài khoản, tên người nhận, số tiền và nội dung trên ứng dụng ngân hàng trước khi xác nhận. Đối soát tiền thực nhận trên sao kê. Nếu trùng họ tên và số tiền, kiểm tra thêm mã giao dịch và thời điểm. Không tự đánh dấu đã thanh toán. Đơn cũ đang chờ có thể đã chuyển theo mã đơn.
- Các đơn COD, đã hủy hoặc đã thanh toán không hiện QR. Kiểm tra quyền xem đơn đăng nhập và đơn khách được giữ nguyên.

## Kiểm tra kỹ thuật

Có thể chạy `python3 test_install.py /duong/dan/ung-dung` từ thư mục bản vá để kiểm tra bộ cài trên bản sao nguồn. `python3 install.py /duong/dan/ung-dung --check` chỉ liệt kê các thay đổi. Các mẫu quản trị được nhận diện sẽ hiển thị lời nhắn dự kiến và mã đơn dự phòng.

Đã thử cài trên mã nguồn tham chiếu V11 và biến thể có đơn vãng lai. Đã kiểm tra lớp Java 21 với ZXing 3.5.3, dùng mô phỏng Spring và dữ liệu đơn hàng. Đã đọc lại ảnh sinh ra bằng ZBar ở 220, 255, 300, 320 px và kiểm tra thao tác đổi QR, sao chép với DOM mô phỏng. Kiểm tra trên ứng dụng ngân hàng thực tế vẫn cần thực hiện sau khi triển khai.
