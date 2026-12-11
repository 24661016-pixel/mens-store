# MENS STORE — Kho trực quan, chạm sản phẩm để xem size (V2)

Bản cập nhật thay trang **/quan-tri/ton-kho-size** từ bảng đơn giản thành thẻ có ảnh/tên/tổng tồn. Chạm vào sản phẩm: điện thoại mở bảng chi tiết dạng bottom sheet, máy tính mở hộp thoại; chọn size xem còn bao nhiêu, size hết bị khóa. Có tìm kiếm, lọc sắp hết, và nút Điều chỉnh tồn kho. Trong danh sách sản phẩm Admin, bấm tên mẫu cũng mở chi tiết kho. Dùng tồn kho thật từ `mens_size_stock`, không tạo số lượng demo.

**Màu sắc:** được đọc từ mô tả hoặc tên sản phẩm, một màu cho từng mẫu hiện tại. Đây chưa phải biến thể màu × size lưu riêng, vì database/checkout hiện có chưa hỗ trợ. Muốn nhiều màu cho một mã sản phẩm phải nâng cấp cả giỏ hàng và đặt hàng.

## Cài tại Codespaces

Trước đây container MySQL của bạn gặp `RWLayer ... unexpectedly nil`. Không chạy SQL hoặc build lại website cho đến khi `docker compose ps` xác nhận `db Up (healthy)` và bạn sao lưu DB thành công. Không xóa volume MySQL.

Trong Terminal:

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:nang-cap-kho-dang-the/mens-inventory-picker-v2.zip > /tmp/mens-inventory-picker-v2.zip
mkdir -p /tmp/mens-inventory-picker-v2
unzip -oq /tmp/mens-inventory-picker-v2.zip -d /tmp/mens-inventory-picker-v2
python3 /tmp/mens-inventory-picker-v2/install.py /workspaces/mens-store/mens-store --check
```

Nếu CHECK OK, đọc `README.md` trong ZIP. Nếu bản cũ đã có `MensSizeInventory.java` thì bản vá chỉ nâng giao diện và Java helper, **không chạy lại SQL**. Nếu hoàn toàn chưa cài tính năng tồn kho theo size, cần sao lưu MySQL, áp dụng `sql/upgrade_size_inventory.sql` một lần theo README.

```bash
python3 /tmp/mens-inventory-picker-v2/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ khi BUILD SUCCESS và DB khỏe:
docker compose build web && docker compose up -d --no-deps --no-build web
```

Khi cài mới, lần đầu phân bổ số lượng các size phải có tổng bằng `so_luong_ton` hiện tại. Không tự chia tồn. Giao dịch đặt hàng phải lưu size; bộ cài từ chối nếu không phát hiện luồng size-aware. Nếu bất kỳ file nào đã chỉnh riêng không đúng phiên bản, bộ cài cũng từ chối ghi đè. Không dùng `docker compose down -v`.

## Kiểm thử

Đã thử `py_compile`, `node --check`, `javac --release 21` qua Spring/JDBC stubs cho 3 lớp Java, kiểm thử phân loại size và trích màu, `--check` / `--apply` bản chưa cài, upgrade V1, idempotency, chống ghi đè, parse HTML. **Chưa test Maven, MySQL/Thymeleaf và trình duyệt trên Codespace đang chạy**. Trình duyệt headless trong môi trường chuẩn bị file bị chặn truy cập file/localhost (`ERR_BLOCKED_BY_ADMINISTRATOR`), nên không nhận là đã kiểm chứng thao tác end-to-end.

Trong ZIP có bản xem thử `DEMO-giao-dien.html` với số liệu giả cùng asset demo. Cũng có thể tải file demo độc lập từ ChatGPT.
