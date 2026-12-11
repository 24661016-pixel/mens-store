# Bản nâng cấp V4 — quản lý sản phẩm, tồn kho và đối chiếu đơn hàng

Bản V4 bổ sung trang Admin **/quan-tri/kho-hang** và nâng cấp **/quan-tri/san-pham** để hiển thị tồn từng size, tổng còn hàng, tổng số sản phẩm đã đặt (không gồm hủy), sản phẩm trong đơn đang xử lý, đã hoàn tất, đã hủy. Nếu tổng size không bằng `san_pham.so_luong_ton`, báo **LỆCH** thay vì tự thay số liệu.

**Nguyên tắc:** Tồn hiện tại **không phải** tổng số lượng trong các đơn hàng. Đơn đã được trừ khi đặt, hoàn lại đúng một lần khi hủy hợp lệ. Không sửa số lượng của đơn hàng đã đặt hay dữ liệu kinh doanh.

## Cài trên Terminal Codespaces (không dán vào file Java)

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:nang-cap-admin-kho-v4/mens-warehouse-admin-v4.zip > /tmp/mens-warehouse-admin-v4.zip
mkdir -p /tmp/mens-warehouse-admin-v4
unzip -oq /tmp/mens-warehouse-admin-v4.zip -d /tmp/mens-warehouse-admin-v4
python3 /tmp/mens-warehouse-admin-v4/install.py /workspaces/mens-store/mens-store --check
```

**Phải có kho theo size V3** (các hook `reserveForLine`, `restoreForCanceledOrder`, bảo vệ sửa tổng kho và các bảng `mens_size_stock`, `mens_size_reservation`, `mens_size_stock_audit`). Nếu `--check` từ chối thì **dừng**, không ép cài. Đảm bảo MySQL khỏe, sao lưu database và kiểm tra Docker trước khi áp dụng.

Sau khi thấy `CHECK OK` và đảm bảo an toàn dữ liệu:

```bash
python3 /tmp/mens-warehouse-admin-v4/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ sau BUILD SUCCESS và MySQL Up (healthy):
docker compose build web
docker compose up -d --no-build web
```

Nếu Admin sản phẩm đã được tùy chỉnh và `--check` từ chối, có chế độ chỉ cài **trang kho độc lập** (giữ nguyên Admin cũ):
```bash
python3 /tmp/mens-warehouse-admin-v4/install.py /workspaces/mens-store/mens-store --standalone-check
python3 /tmp/mens-warehouse-admin-v4/install.py /workspaces/mens-store/mens-store --standalone-apply
```

Sau khởi động: `/quan-tri/kho-hang`, trang sản phẩm `/quan-tri/san-pham`.

ZIP gồm mã nguồn Java (controller/service), Thymeleaf, CSS/JS, công cụ cài, rollback, bản demo HTML, SQL **chỉ đọc**, README và báo cáo kiểm thử. Đã thử Java 21 với JDBC/Spring mô phỏng, các trạng thái đơn, tổng size, sai lệch, không phân bổ, cài lại, sao lưu/hoàn tác và cú pháp JS. **Chưa được chạy trên website/Codespace thực tế**; repository GitHub hiện chỉ có các ZIP/bản vá, không có bản mã Java đang chạy để áp dụng trực tiếp bằng connector. Nếu Docker còn báo `RWLayer` / `lease not found`, dừng triển khai, không xóa volume hoặc MySQL.
