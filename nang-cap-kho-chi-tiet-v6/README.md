# MENS STORE — Bảng tồn kho chi tiết theo từng sản phẩm và size (V6)

V3 đã cung cấp cơ chế cập nhật từng size và trừ/hoàn kho trong giao dịch. V5 đã có trang Admin `/quan-tri/nhap-kho` để chỉnh S, M, L, XL, XXL, size quần 28–36 và phụ kiện. V6 bổ sung **nhìn thấy từng size và số lượng ngay trên thẻ sản phẩm**, không cần mở trang chi tiết, và **xuất CSV kho thật** (đang xử lý/hoàn tất/hủy là số sản phẩm đã đặt, KHÔNG cộng vào tồn còn lại).

**Bảo vệ số liệu:** V6 không tự chia tổng tồn thành các size, không sửa MySQL và không sửa số lượng đơn hàng. Nếu mới có tổng 31 mà chưa có dữ liệu size, phải nhập số lượng kiểm kê thực tế. Tình trạng `CHUA_PHAN_BO`, `KHOP`, `LECH_KHO` sẽ được thể hiện rõ.

## Kiểm tra (không thay đổi file)

Chạy trong Terminal Codespaces, KHÔNG dán vào Java:
```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:nang-cap-kho-chi-tiet-v6/bootstrap.sh > /tmp/mens-v6-bootstrap.sh
bash /tmp/mens-v6-bootstrap.sh /workspaces/mens-store/mens-store
```

Nếu thiếu V3/V5, cài **các gói tiền đề trong repo** `nang-cap-kho-theo-size-v3/` và `nang-cap-nhap-kho-size-v5/` theo README của từng bản và kiểm tra lại; đừng ép ghi đè nếu phiên bản khác. Kiểm tra MySQL `docker compose ps`, yêu cầu DB chạy và có các bảng `mens_size_stock`, `mens_size_reservation`, `mens_size_stock_audit`. Nếu Docker báo `RWLayer`/`lease not found`, xử lý Docker trước; KHÔNG xóa volume.

**Đọc tồn thực tế, không ghi dữ liệu:**
```bash
python3 /tmp/mens-stock-v6/verify_codespace.py /workspaces/mens-store/mens-store --db
```

**Sao lưu MySQL trước khi cài:**
```bash
cd /workspaces/mens-store/mens-store
mkdir -p backups
B="backups/mens-before-v6-$(date +%Y%m%d-%H%M%S).sql"
docker compose exec -T db sh -c 'exec mysqldump -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" --no-tablespaces --single-transaction "$MYSQL_DATABASE"' > "${B}.tmp" && test -s "${B}.tmp" && mv "${B}.tmp" "$B"
```

**Chỉ sau CHECK OK, MySQL healthy và sao lưu thành công:**
```bash
python3 /tmp/mens-stock-v6/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Nếu BUILD SUCCESS và Docker ổn định:
docker compose build web && docker compose up -d --no-build web
```

Mở `/quan-tri/nhap-kho`. Từng thẻ sản phẩm hiện size cùng số còn; bấm sản phẩm để sửa từng size, tổng tự tính; có link **Xuất CSV số lượng từng size**. Nếu đã phân bổ thì số tồn còn lại chính xác sau mỗi đơn, theo logic V3 (cần kiểm thử MySQL thật).

Gói đầy đủ bao gồm V3/V5/V6, test, bản SQL kiểm tra chỉ đọc và hướng dẫn trong file ZIP được bàn giao ở cuộc hội thoại. GitHub commit bản vá KHÔNG tự chạy trong Codespaces. Đã kiểm thử `javac --release 21` với Spring/JDBC giả lập, CSV UTF-8, kiểm tra tình trạng, bộ cài --check/--apply/idempotency/rollback. **Chưa kiểm thử Maven/MySQL/Codespaces thật.**

**Hoàn tác:** trình cài sẽ in thư mục backup; dùng `python3 /tmp/mens-stock-v6/rollback.py <thu_muc_backup> --check` rồi `--apply` nếu không có thay đổi mới.