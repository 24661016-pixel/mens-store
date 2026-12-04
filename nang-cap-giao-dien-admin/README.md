# MENS STORE — Nâng cấp giao diện Admin tinh gọn

Gói chỉ thay đổi CSS/JavaScript và thêm tham chiếu asset vào template Admin, không sửa Java, SQL, dữ liệu đặt hàng hay tài khoản. Phù hợp ảnh chụp giao diện ngày 04/12/2026.

**Đổi mới:** Menu chính gọn Tổng quan / Đơn hàng / Sản phẩm; các mục còn lại nhóm vào Khách hàng / Vận hành / Khác, giữ nguyên đường dẫn. Bộ lọc báo cáo được thu gọn, chỉ hiện Từ ngày/Đến ngày khi chọn khoảng tùy chỉnh. 5 trạng thái đơn là liên kết nhanh. Làm rõ thẻ doanh thu, khách hàng, biểu đồ; gom chú thích dài vào “Cách tính các chỉ số”. Responsive.

## Cài đặt bằng Terminal GitHub Codespaces

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:nang-cap-giao-dien-admin/mens-admin-clean.zip > /tmp/mens-admin-clean.zip
mkdir -p /tmp/mens-admin-clean
unzip -oq /tmp/mens-admin-clean.zip -d /tmp/mens-admin-clean
python3 /tmp/mens-admin-clean/install.py /workspaces/mens-store/mens-store --check
```

Chỉ khi thấy `CHECK OK - KHONG SUA FILE NAO`, tiếp tục:

```bash
python3 /tmp/mens-admin-clean/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chi khi BUILD SUCCESS:
docker compose build web && docker compose up -d --no-build web
```

Bộ cài sao lưu các file trước khi sửa vào `$HOME/mens-admin-ui-backup-*`, in đường dẫn để hoàn tác bằng `rollback.py`; không ghi đè CSS/JS đã tùy chỉnh, chạy lại không sửa trùng.

Bộ ZIP có README và TEST_REPORT, mã nguồn CSS/JS, install.py, rollback.py. Kiểm tra đã đạt: Python py_compile, Node --check, preflight, apply, idempotency, chặn ghi đè, giữ nguyên SHA-256 của các file Java, 5 trạng thái + biểu đồ + biểu mẫu gốc. Chưa kiểm chứng trực tiếp trên Codespace thật; thử hiển thị bằng Chromium headless bị chặn/timeout trong môi trường kiểm thử.
