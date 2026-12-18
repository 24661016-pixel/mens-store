# MENS STORE — V7: Tự động cộng tổng tồn khi nhập thêm từng size

Bản cập nhật V7 **không phải công cụ tự chia tồn kho theo size**. Nó thêm chế độ **Nhập thêm hàng (cộng dồn)** vào trang Admin `/quan-tri/nhap-kho` đã có ở V5/V6, đồng thời giữ chế độ **Kiểm kê / đặt lại số còn**.

## Cơ chế

- Khi sản phẩm đã phân bổ size, mặc định **Nhập thêm hàng**. Mỗi ô hiển thị số chiếc **bổ sung**, bắt đầu từ 0. Ví dụ size L đang còn 10, nhập 5 thì sau khi lưu size L thành 15. Mọi ô được tính cùng lúc: tổng sau lưu = tổng tất cả size sau cộng thêm.
- Bảng tổng thay đổi tức thì ngay khi gõ (chỉ là **xem trước**). Chỉ khi Admin nhấn **Nhập thêm vào kho**, Spring mới lưu các lượng tuyệt đối của từng size và tổng vào MySQL trong cùng transaction, qua `MensStockIntakeGuard` + `MensSizeInventory.update` đã có.
- Chuyển sang **Kiểm kê / đặt lại số còn** để chỉnh toàn bộ lượng còn thực tế, không cộng dồn.
- **Lần đầu phân bổ** với tổng đang >0 (ví dụ 31) vẫn phải phân bổ đúng tổng 31 chiếc; không thể tự giả định lượng của size. Sau khi phân bổ, mới nhập thêm bằng chế độ cộng dồn.
- **Sản phẩm mới có tổng 0 và chưa phân bổ** có thể nhập từng size lần đầu, tổng tăng từ 0 lên tổng nhập; cần ghi lý do để lưu lịch sử. Sản phẩm có đơn cũ còn khả năng hủy vẫn bị chặn như V3.
- Lưu lý do nhập hàng/kiểm kê khi tổng tồn thay đổi. Mỗi size tối đa 1.000.000, tổng tối đa 1.000.000.
- Trừ đúng size khi khách đặt, hoàn đúng size khi hủy hợp lệ theo V3. Không sửa số lượng của những đơn hàng đã đặt. **Tổng tồn không phải tổng sản phẩm trong đơn hàng.**
- Giữ toàn bộ trường `snapshot_total`, `snapshot_managed`, `snapshot_<size>`: khi có đơn mới làm thay đổi kho trước lúc Admin lưu, request bị từ chối thay vì ghi đè hàng vừa bán.

## Thay đổi mã nguồn

- `src/main/resources/templates/admin/stock-intake.html`: thêm chọn **Nhập thêm / Kiểm kê** và input ẩn chứa lượng tuyệt đối gửi về server; input hiển thị chỉ nhập lượng cần cộng. Giữ CSRF, form, các snapshot và link quản trị.
- Thêm `stock-intake-v7.js`: tính tổng trực tiếp, kiểm tra số nguyên, hạn mức, lý do; gửi tuyệt đối cho service V3.
- Thêm `stock-intake-v7.css`: tạo bảng chọn gọn, responsive.
- Sửa tối thiểu `MensSizeInventory.java`: cho phép nhập lần đầu từ kho 0 khi có lý do (còn lại giữ nguyên bảo vệ ban đầu và transaction).

## Điều kiện

Ứng dụng hiện tại phải có **V3/V5** (các lớp `MensSizeInventory`, `MensStockIntakeGuard`, trang `admin/stock-intake.html`, mã trừ/hoàn theo size trong `OrderRepository`) và quyền Admin trên `/quan-tri`. Có thể có V6. Nếu mã nguồn đã khác cấu trúc, `--check` **từ chối chỉnh sửa**.

## Cài trên Terminal GitHub Codespaces

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:tu-dong-cong-ton-kho-size-v7/mens-stock-auto-sum-v7.zip > /tmp/mens-stock-auto-sum-v7.zip
mkdir -p /tmp/mens-stock-auto-sum-v7
unzip -oq /tmp/mens-stock-auto-sum-v7.zip -d /tmp/mens-stock-auto-sum-v7
python3 /tmp/mens-stock-auto-sum-v7/install.py /workspaces/mens-store/mens-store --check
```

Nếu `CHECK OK`, xác nhận MySQL chạy, sao lưu database và kiểm tra bản sao lưu thành công:

```bash
cd /workspaces/mens-store/mens-store
docker compose ps -a
mkdir -p backups
B="backups/before-stock-v7-$(date +%Y%m%d-%H%M%S).sql"
docker compose exec -T db sh -c 'exec mysqldump -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" --no-tablespaces --single-transaction "$MYSQL_DATABASE"' > "${B}.tmp" && test -s "${B}.tmp" && mv "${B}.tmp" "$B"
```

Chỉ sau khi sao lưu thành công:

```bash
python3 /tmp/mens-stock-auto-sum-v7/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ khi BUILD SUCCESS, MySQL healthy và Docker không còn lỗi storage:
docker compose build web && docker compose up -d --no-build web
```

Mở `/quan-tri/nhap-kho`, chọn sản phẩm đã phân bổ size. Ví dụ tổng 31, nhập thêm 5 vào L: preview lên 36, ghi lý do và bấm **Nhập thêm vào kho**, tải lại trang để thấy tổng mới. Đối chiếu `/quan-tri/ton-kho-size/{id}` và API tồn kho nếu đã cài.

## Hoàn tác mã nguồn

`--apply` tạo backup tại `$HOME/mens-stock-v7-backup-*` và in đường dẫn. Chỉ hoàn tác nếu các file chưa bị sửa tiếp:

```bash
python3 /tmp/mens-stock-auto-sum-v7/rollback.py '<DUONG_DAN_BACKUP>' --check
python3 /tmp/mens-stock-auto-sum-v7/rollback.py '<DUONG_DAN_BACKUP>' --apply
```

Không tự hoàn tác số lượng đã nhập MySQL; điều chỉnh kho cần kiểm kê và ghi lý do. Không xóa volume Docker/MySQL.

## Trạng thái kiểm thử

- JavaScript syntax với Node.js 22: đạt.
- Test trình duyệt Chromium/Playwright trên mẫu DOM thực (mã chạy thật, MySQL giả): đạt chế độ cộng dồn 31→36, chuyển kiểm kê, nhập lần đầu 0→3 và yêu cầu lý do.
- Java 21 với Spring/JDBC stub: đạt (0→5, 5→10, chống snapshot cũ, bảo vệ tồn kho 31 chưa phân bổ).
- Bộ cài `--check` không ghi file, `--apply`, idempotent, từ chối mã khác, rollback: đạt.
- **Chưa chạy Maven/MySQL/website thật trong Codespaces**, cần xác minh môi trường trước khi dùng đơn thực tế. Docker trước đây đã có lỗi RWLayer và lease not found; nếu chưa khắc phục, không chạy build hoặc chỉnh database.
