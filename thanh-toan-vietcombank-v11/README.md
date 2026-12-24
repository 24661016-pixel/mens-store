# MENS STORE — V11: khôi phục cấu hình nhận tiền Vietcombank và VietQR thật

V11 tái sử dụng bộ tạo VietQR NAPAS247 cục bộ V9 và chính sách Vietcombank-only V10 đã được lưu trong repository. Bộ cài kiểm tra hai bản vá trong thư mục tạm trước khi thay đổi dự án, xóa tất cả dòng cấu hình trùng lặp của **bốn biến ngân hàng** trong .env, ghi duy nhất bộ cấu hình mới, bỏ mặc định ngân hàng cũ trong Java, kiểm tra Compose, giữ nguyên thông tin MySQL, tài khoản Admin và các cài đặt không liên quan. Không commit .env, số tài khoản, tên người nhận hoặc thông tin bí mật lên GitHub.

**Trước khi thực hiện:** Đối soát các đơn chuyển khoản cũ còn chờ thanh toán (tránh yêu cầu khách chuyển hai lần). Xác nhận số tài khoản và tên chủ tài khoản trực tiếp trong ứng dụng Vietcombank. Không nhập mật khẩu ngân hàng hay OTP.

## Chạy trong Terminal Codespaces

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:thanh-toan-vietcombank-v11/apply.py > /tmp/mens-vcb-v11.py
python3 /tmp/mens-vcb-v11.py "$PWD" "$PWD/mens-store" --account YOUR_ACCOUNT --holder 'YOUR ACCOUNT HOLDER' --apply --deploy
```

Thay hai giá trị minh họa bằng thông tin Vietcombank thực (tên in hoa, không dấu). Không cần nhập lại DONG Y. Khi sử dụng --deploy, bộ cài kiểm tra cấu hình dịch vụ, trạng thái DB, compile Maven, build lại web, chỉ tạo lại container web và xác nhận bốn biến ngân hàng đang chạy trong container. Không xóa database, Docker volume hoặc đơn hàng. Không chạy lại hoặc xóa volume nếu Docker báo lỗi lưu trữ. Nếu bộ cài nhận ra phiên bản nguồn lạ, dừng và giữ nguyên cấu hình. Nếu compile hoặc build thất bại *sau* khi sửa nguồn và .env, mã nguồn mới và bản sao lưu vẫn tồn tại; container cũ không tự động bị xóa. Bản sao lưu riêng nằm trong thư mục HOME của Codespace.

## Kiểm tra

- Kiểm tra trang đặt hàng ghi Vietcombank, chọn chuyển khoản và đặt một đơn thử.
- QR được tạo trên server theo số tiền và mã của đơn đã lưu, không dùng ảnh Internet hoặc tài khoản mẫu.
- Quét QR bằng app ngân hàng và xác minh người nhận, ngân hàng, số tài khoản, số tiền và mã đơn trước khi xác nhận. Không thực hiện giao dịch thật trong bước kiểm tra.
- Admin chỉ xác nhận đã thanh toán khi đối soát tiền thực nhận trong ngân hàng.
- COD không đổi. Không ghi đè lịch sử hoặc tự động xác nhận tiền.

## Kiểm thử

`python3 thanh-toan-vietcombank-v11/test_apply.py` chạy 5 kiểm thử gồm: loại cấu hình cũ/trùng lặp, giữ thiết lập không liên quan, xác thực đầu vào, hoàn tác khi kiểm tra lỗi, và kết hợp V9/V10 trên fixture nguồn mô phỏng với code installer V9/V10 thật. Chưa chạy trên Codespace live, Maven/Compose live hoặc kiểm thử QR bằng một ứng dụng ngân hàng thật.
