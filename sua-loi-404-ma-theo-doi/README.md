# MENS STORE — Sửa lỗi HTTP 404 nút tạo mã theo dõi

Lỗi: trang `/quan-tri/don-hang/6/tao-ma-theo-doi` báo 404. Nguyên nhân có khả năng là controller POST cũ đã bị script khôi phục trang web vô hiệu hóa, trong khi biểu mẫu HTML vẫn trỏ tới đường này, hoặc container web chưa build mã mới. Bản vá dùng endpoint mới tách biệt, không bật lại các lớp `ApplicationRunner` cũ từng gây sự cố.

## Cài đặt an toàn từ Codespaces Terminal

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:sua-loi-404-ma-theo-doi/mens-404-tracking-hotfix.zip > /tmp/mens-404-tracking-hotfix.zip
mkdir -p /tmp/mens-404-tracking-hotfix
unzip -oq /tmp/mens-404-tracking-hotfix.zip -d /tmp/mens-404-tracking-hotfix
python3 /tmp/mens-404-tracking-hotfix/apply.py /workspaces/mens-store/mens-store --check
```

Chỉ nếu CHECK OK, sao lưu database trước khi dùng mã vận chuyển, sau đó:

```bash
python3 /tmp/mens-404-tracking-hotfix/apply.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ khi BUILD SUCCESS:
docker compose up -d --build web
```

Admin mở lại `/quan-tri/don-hang/6/xu-ly`, chọn GHN/GHTK/Viettel Post và bấm nút tạo mã. Mã MT- là mã **theo dõi nội bộ của MENS STORE**, không phải mã vận đơn chính thức của hãng. GET vào endpoint không làm thay đổi DB; POST có CSRF tạo mã một lần cho đơn đã xác nhận/đang giao. Không đổi hãng khi đơn đang giao; không ghi đè mã vận đơn chính thức.

Bản ZIP chứa README và TEST_REPORT chi tiết. Kiểm thử: `javac --release 21` với Spring/JDBC stub, tạo mã idempotent, dữ liệu thử ở trạng thái chưa xác nhận/đang giao/đã hủy, chống ghi đè, installer cài thử trên 2 biến thể mã, chạy lại không trùng. **Chưa chạy được Maven/MySQL/Docker trong Codespace thật**.
