# MENS STORE – Nhập kho theo từng sản phẩm và size (V5)

## Mục đích

Trang Admin **`/quan-tri/nhap-kho`** cho phép mở từng sản phẩm để nhập S/M/L/XL/XXL, size quần 28–36 hoặc phụ kiện theo mẫu. Mỗi ô là số chiếc **thực tế còn trong kho**. Tổng tồn sản phẩm được tính từ các ô size và lưu bởi service V3 trong một transaction. Mã sản phẩm, tên, giá và đơn hàng cũ không bị đổi.

Đơn hàng là số liệu riêng: `Đang xử lý`, `Đã hoàn tất`, `Đã hủy` lấy từ `chi_tiet_don_hang.so_luong` theo `don_hang.trang_thai` để tham khảo/đối chiếu. **Không được lấy tổng hàng trong đơn để đặt thành tồn kho.** Khi đặt hàng, hệ thống V3 trừ đúng size một lần; khi hủy hợp lệ, hệ thống V3 hoàn đúng size một lần. V5 không sửa nghiệp vụ đặt hàng, chỉ tái sử dụng service đó.

### Thay đổi mới so với V3/V4

- Nhập từng size trực tiếp trên **danh sách tất cả sản phẩm**, không cần mở một form riêng ở mỗi trang.
- Hiển thị tổng hiện tại, tổng vừa nhập, số chiếc trong đơn đang xử lý/hoàn tất/hủy.
- Lọc nhanh sản phẩm chưa phân bổ size, đã phân bổ và có số liệu lệch.
- Lần phân bổ đầu: **tổng các size bắt buộc bằng tổng tồn đang lưu**. Không có dữ liệu kiểm kê thì không chia ngẫu nhiên.
- Khi nhập thêm hàng/kiểm kê sau phân bổ: có thể tăng/giảm tổng bằng cách sửa size, **bắt buộc ghi lý do**.
- Chống ghi đè tồn kho cũ: khóa dòng sản phẩm và từng size ở MySQL, so khớp ảnh chụp tồn trước khi cập nhật. Nếu có đơn phát sinh, yêu cầu tải lại.
- Giữ CSRF và quyền `ROLE_ADMIN`, lưu lịch sử nhập/điều chỉnh bằng cơ chế V3.
- Có link mới từ `Admin → Sản phẩm` và trang kho size V3 nếu nhận diện được cấu trúc HTML cũ.

## Yêu cầu bắt buộc

Bản **MENS STORE tồn kho theo size V3** phải được triển khai đầy đủ trước đó, gồm ba bảng SQL và đoạn tích hợp trong `OrderRepository`/`ShopRepository`. V5 tự kiểm tra; nếu thiếu thì từ chối cài, không ghi đè. Không tự cài V3 hoặc tự chạy migration trên cơ sở dữ liệu đang có đơn hàng. Không được xóa volume MySQL.

GitHub repository hiện chủ yếu có **các gói bản vá ZIP**, không phải toàn bộ code sống trong Codespace. Commit bản V5 lên GitHub **không tự động sửa máy chủ đang chạy**; phải chạy `install.py` ngay trong Codespace và biên dịch/build lại.

## Cài an toàn từ Terminal GitHub Codespaces

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:nang-cap-nhap-kho-size-v5/mens-stock-intake-v5.zip > /tmp/mens-stock-intake-v5.zip
mkdir -p /tmp/mens-stock-intake-v5
unzip -oq /tmp/mens-stock-intake-v5.zip -d /tmp/mens-stock-intake-v5
python3 /tmp/mens-stock-intake-v5/install.py /workspaces/mens-store/mens-store --check
```

Nếu `CHECK OK` và MySQL đang `Up (healthy)` thì sao lưu dữ liệu **trước khi áp dụng**:

```bash
cd /workspaces/mens-store/mens-store
docker compose ps
mkdir -p backups
BACKUP="backups/mens-before-stock-v5-$(date +%Y%m%d-%H%M%S).sql"
docker compose exec -T db sh -c 'exec mysqldump -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" --no-tablespaces --single-transaction "$MYSQL_DATABASE"' > "${BACKUP}.tmp" && test -s "${BACKUP}.tmp" && mv "${BACKUP}.tmp" "$BACKUP"
```

Sau khi có bản sao lưu, chạy:

```bash
python3 /tmp/mens-stock-intake-v5/install.py /workspaces/mens-store/mens-store --apply
mvn -DskipTests compile
# Chỉ nếu BUILD SUCCESS:
docker compose build web && docker compose up -d --no-build web
```

Mở **`/quan-tri/nhap-kho`**, chọn sản phẩm, nhập từng size và bấm lưu. Ví dụ sản phẩm SP008 có tổng 31 chiếc: người quản lý **phải nhập số lượng thực tế** từng size, cộng lại đúng 31 trong lần đầu. Không thể suy ra 31 chiếc gồm bao nhiêu chiếc S/M/L/... từ dữ liệu tổng.

Nếu Docker còn lỗi `RWLayer ... unexpectedly nil` hoặc `lease ... not found`, **dừng trước khi build/cập nhật MySQL** và xử lý Docker trước. Không chạy `docker compose down -v` hoặc `docker volume prune`.

## Hoàn tác mã nguồn

Installer ghi đường dẫn backup `~/mens-stock-v5-backup-...`. Khi cần hoàn tác:

```bash
python3 /tmp/mens-stock-intake-v5/rollback.py "<DUONG_DAN_BACKUP_IN_RA>" --check
python3 /tmp/mens-stock-intake-v5/rollback.py "<DUONG_DAN_BACKUP_IN_RA>" --apply
```

Chỉ hoàn tác nếu file mới chưa bị sửa tiếp. Không xóa dữ liệu MySQL; số lượng đã nhập thực tế không được tự đảo ngược, cần kiểm kê để thay đổi.

## Phạm vi kiểm thử

Đã kiểm tra: Python syntax, JavaScript syntax, HTML parser, Java 21 với mô phỏng Spring/JDBC, kiểm tra khóa dữ liệu bị thay đổi, cài/kiểm tra/idempotent/rollback trên fixture mô phỏng mã nguồn V3. **Chưa chạy Maven, Thymeleaf, MySQL hay website thực tế trên Codespace của bạn**; không khẳng định đã tự động áp dụng lên website khi chỉ mới commit lên GitHub.
