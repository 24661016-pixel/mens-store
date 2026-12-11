# MENS STORE — quản lý tồn kho chi tiết theo size

Bản cập nhật cho MENS STORE 2.1.1 đã hỗ trợ chọn size trong luồng đặt hàng. Có trang Admin /quan-tri/ton-kho-size với số lượng S–XXL, quần 28–36, phụ kiện Theo mẫu. Tạo bảng SQL riêng, ghi sổ từng size, trừ đúng size khi bán và hoàn đúng size khi hủy trong transaction. Không tự phân chia tồn hiện tại.

**Cài trên Codespaces:**
```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:nang-cap-ton-kho-theo-size/mens-size-stock.zip > /tmp/mens-size-stock.zip
mkdir -p /tmp/mens-size-stock
unzip -oq /tmp/mens-size-stock.zip -d /tmp/mens-size-stock
python3 /tmp/mens-size-stock/install.py /workspaces/mens-store/mens-store --check
```

Nếu báo CHECK OK, sao lưu MySQL:
```bash
cd /workspaces/mens-store/mens-store
mkdir -p backups
docker compose exec -T db sh -c 'exec mysqldump -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" --single-transaction "$MYSQL_DATABASE"' > backups/mens-store-before-size.sql
docker compose exec -T db sh -c 'exec mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' < /tmp/mens-size-stock/sql/upgrade_size_inventory.sql
python3 /tmp/mens-size-stock/install.py /workspaces/mens-store/mens-store --apply
mvn -DskipTests compile
# Chỉ khi BUILD SUCCESS:
docker compose build web && docker compose up -d --no-deps --no-build web
```

**Chú ý:** Installer từ chối bản mã chưa có lưu size `OrderRepository.insertLine(..., String size)` và `OrderService` chưa truyền `line.size()`; tuyệt đối không ép cài để tránh sai lệch tồn kho. Script sao lưu file, idempotent. Chưa thể biên dịch Maven/MySQL trên Codespace người dùng. Xem README.md và TEST_REPORT.md trong ZIP trước khi dùng thật. Không chạy `docker compose down -v`.