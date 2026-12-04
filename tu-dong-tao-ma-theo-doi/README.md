# MENS STORE — Tự động tạo mã theo dõi nội bộ khi lưu vận chuyển

**Mục tiêu:** Sau khi Admin chọn GHN, GHTK hoặc Viettel Post và nhấn **Lưu vận chuyển**, website tự tạo mã theo dõi nội bộ dạng `MT-GHN-...` / `MT-GHTK-...` / `MT-VIETTEL_POST-...` và lưu trong MySQL. Không cần nhấn thêm nút tạo mã riêng. Đơn hàng `MS...` hiện đã sinh tự động trong `OrderService.java` và không bị thay đổi.

**Phân biệt mã:** `MT-...` là mã tra cứu **nội bộ của MENS STORE**, không phải mã vận đơn thật của GHN/GHTK/Viettel Post. Không điền mã nội bộ vào trường “Mã vận đơn chính thức của hãng”; mã thật chỉ do hãng cấp qua API hoặc sau khi lập vận đơn ở hệ thống hãng.

## Cài đặt Codespaces (dán vào Terminal, không dán vào .java)

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:tu-dong-tao-ma-theo-doi/enable-auto-reference.py.gz > /tmp/mens-auto-reference.py.gz
gzip -dc /tmp/mens-auto-reference.py.gz > /tmp/mens-auto-reference.py
python3 /tmp/mens-auto-reference.py /workspaces/mens-store/mens-store --check
```

Nếu hiện `CHECK OK`, cài bản sửa rồi kiểm tra:

```bash
python3 /tmp/mens-auto-reference.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ khi BUILD SUCCESS:
docker compose up -d --build web
```

Mở `/quan-tri/don-hang/<id>/xu-ly` trong tài khoản Admin, chọn hãng trong trường **Đơn vị vận chuyển**, để trống ô **Mã vận đơn chính thức**, rồi bấm **Lưu vận chuyển**. Nếu đơn đã xác nhận/đang giao, hệ thống tự tạo/lấy lại mã nội bộ, hiển thị thông báo. Nếu trang đã có phần tra cứu nội bộ V2 thì mã được đọc qua `/quan-tri/don-hang/<id>/ma-noi-bo-v2`.

## Phạm vi và an toàn
- Sửa **MensShippingAdminController.java** và xử lý lỗi `public final class` của **MensTrackingActionV2Service.java** nếu còn, tránh lỗi Spring CGLIB đã gặp.
- Chặn việc đổi hãng khi đơn đã có mã nội bộ của hãng khác. Giữ nguyên mã khi thao tác lại cùng hãng.
- Không ghi đè mã vận đơn chính thức đã có, không sửa giá, đơn hàng, điểm thưởng, giỏ hàng, MySQL schema hoặc mật khẩu.
- Bản vá yêu cầu service V2 và các bảng shipping/events hiện có; nếu file/phiên bản khác, `--check` sẽ từ chối và không ghi đè.
- `--apply` sao lưu các file trước khi chỉnh vào thư mục `$HOME/mens-auto-ref-backup-*`; chạy lặp không sửa trùng.

## Kiểm thử
- Python `py_compile`, cài `--check`/`--apply` trên fixture MENS STORE 2.1.1, chạy lần 2 không trùng: **đạt**.
- Java 21 biên dịch lớp service/controller bằng Spring/JDBC stubs: **đạt**.
- Các trường hợp mô phỏng hãng GHN/GHTK/Viettel Post, giữ mã thật, hãng không hợp lệ, không đổi hãng khi đã cấp mã, xử lý lỗi tạo mã: **đạt**.
- Maven/Docker/MySQL/Thymeleaf trên **Codespace đang chạy**: **chưa thể kiểm thử** vì kết nối GitHub không có quyền thực thi terminal.
