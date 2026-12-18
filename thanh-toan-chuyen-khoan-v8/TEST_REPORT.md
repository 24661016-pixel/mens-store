# Kiểm thử chuyển khoản MENS STORE V8

Đã kiểm tra trên mã tham chiếu MENS STORE 2.1.1 của repository `24661016-pixel/mens-store`:

- **7/7 bài kiểm thử Python đạt**: kiểm tra trước cài, áp dụng lặp không trùng, loại bỏ số tài khoản mặc định, sao lưu/hoàn tác, kiểm tra ngân hàng hợp lệ, bảo toàn mật khẩu trong .env.
- Có sẵn mô hình `CHUYEN_KHOAN` / VietQR, trạng thái `CHO_KIEM_TRA`, quyền Admin xác nhận `DA_THANH_TOAN`, QR dựa trên `order.total()` và `order.code()`.
- File `install.py` đã đối chiếu byte-for-byte với bản được kiểm thử (Git blob SHA `ba735b5ecc1628e9d36c06ad2742ff5e1dea48f2`).
- Chưa chạy thử Maven/MySQL/Web thực tế trong Codespaces; chưa có thông tin tài khoản ngân hàng của chủ shop để kích hoạt.
- Không có tự động xác minh tiền đã chuyển; chức năng là chuyển khoản thủ công và Admin đối soát sao kê.

Không tự đánh dấu đã thanh toán khi khách bấm đặt hàng/quét QR. Không xóa volume MySQL.
