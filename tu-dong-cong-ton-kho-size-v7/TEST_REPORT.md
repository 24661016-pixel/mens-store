# Kết quả kiểm thử MENS STORE V7

| Trường hợp | Kết quả |
|---|---|
| Giao diện chọn Nhập thêm, tự cộng size vào tổng khi gõ | PASS (Chromium + Playwright DOM mô phỏng) |
| Size L từ 10 nhập thêm 5 -> gửi số tuyệt đối 15 | PASS |
| Tổng size 31 + nhập L 5 -> xem trước 36 | PASS |
| Đổi sang Kiểm kê -> khôi phục các giá trị tồn đã có | PASS |
| Nhập kho lần đầu từ 0 cần lý do | PASS (giao diện và Java giả lập) |
| Tồn cũ 31 chưa phân bổ size không được tự thành 35 | PASS (Java giả lập) |
| Snapshot cũ sau khi có đơn mới -> từ chối, không ghi đè | PASS (Java giả lập) |
| `javac --release 21` với Spring/JDBC giả lập | PASS |
| `node --check`, `python3 -m py_compile` | PASS |
| Preflight không sửa, cài đặt, chống cài trùng, rollback, dừng khi khác mẫu | PASS |
| Test hoàn chỉnh `mvn test` / MySQL thật / Docker thật / endpoint trang admin | **CHƯA THỰC HIỆN** (không có Terminal Codespaces) |

**Giới hạn:** Bài test Java dùng JDBC và transaction stub, không kiểm chứng mức cô lập giao dịch MySQL thật. Cần thử bằng sản phẩm mẫu sau khi sao lưu, đối chiếu tổng size = `san_pham.so_luong_ton` và trừ/hoàn kho đúng một lần.
