# Sửa gán hãng vận chuyển cho đơn đang giao

Bản vá này sửa lỗi ở bộ tự động cũ: chỉ tìm trạng thái DA_XAC_NHAN và bỏ qua đơn thiếu bản ghi mens_order_shipping. Phiên bản mới xử lý cả DA_XAC_NHAN, DANG_GIAO và tự khởi tạo dòng vận chuyển còn thiếu, không ghi đè hãng đã nhập hoặc mã vận đơn thật.

Mã đơn hàng MENS STORE (`MS` + thời gian + UUID) đã được tạo tự động trong OrderService; không thay đổi mã hiện có.

**Lưu ý:** Đây là tự gán hãng **dự kiến**, không tạo mã vận đơn của hãng khi chưa tích hợp API thực tế.

## Chạy trong Terminal Codespaces

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:sua-van-chuyen-tu-dong-v2/mens-shipping-fix-v2.zip > /tmp/mens-shipping-fix-v2.zip
mkdir -p /tmp/mens-shipping-fix-v2
unzip -oq /tmp/mens-shipping-fix-v2.zip -d /tmp/mens-shipping-fix-v2
python3 /tmp/mens-shipping-fix-v2/install.py /workspaces/mens-store/mens-store --check
```

Nếu CHECK OK:

```bash
python3 /tmp/mens-shipping-fix-v2/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# chỉ khi BUILD SUCCESS:
docker compose up -d --build web
```

Admin mở `/quan-tri/cau-hinh-van-chuyen`, bật tự động và chọn hãng, bấm **Phân công ngay**, rồi kiểm tra đơn đã xác nhận hoặc đang giao. Nếu script từ chối do khác phiên bản thì không ép chạy hoặc ghi đè file.

## Kiểm thử

Biên dịch hai lớp Java 21 với thư viện mô phỏng, kiểm tra những trạng thái hợp lệ, backfill, không ghi đè vận đơn, không trùng lịch sử, nút chạy ngay, CSRF, sao lưu, kiểm tra trước khi sửa và tính idempotent: đạt. Chưa được kiểm thử Spring Boot/MySQL trên Codespace thực tế. Không thay đổi trạng thái, mã đơn, thanh toán, tồn kho.
