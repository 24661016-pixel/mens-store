# MENS STORE — Theo dõi vận chuyển & Ví điểm thành viên

Gói cập nhật cho dự án Spring Boot MENS STORE trong `mens-store/mens-store`.
Mã được kiểm tra với cấu trúc MENS STORE v2.1.1 và được thiết kế để dừng an toàn khi mã Codespace khác phiên bản. **Chưa chạy Maven/MySQL thực tế trong Codespace**; đây là gói triển khai cần được kiểm thử sau khi áp dụng.

## Tính năng

1. **Khách chưa đăng nhập** vẫn xem và mua hàng theo phiên giỏ hiện có. Sau đặt hàng, trang xác nhận hiển thị liên kết bảo mật và mã tra cứu riêng cho đơn đó. Đường dẫn cho phép kiểm tra ngày đặt, các mốc trạng thái, ngày giao dự kiến và vận đơn (nếu quản trị đã nhập). Không hiển thị địa chỉ/SĐT đầy đủ trên trang tra cứu công khai.
2. **Khách đã đăng nhập** có thể dùng cùng cách tra cứu và vào trang `/tai-khoan/diem-thuong` để xem số dư/lịch sử điểm.
3. **Quản trị** cập nhật ngày giao dự kiến, đơn vị vận chuyển và mã vận đơn tại chi tiết đơn. Mỗi lần thay đổi trạng thái qua luồng hiện có, hệ thống ghi mốc ngày giờ.
4. **Điểm thưởng**: Với đơn của tài khoản đã đăng nhập, sau khi đơn ở trạng thái `HOAN_TAT` **và** đã thanh toán, cộng 1 điểm mỗi 20.000đ tiền hàng thực trả. 1 điểm = 500đ, dùng tối đa 20% tổng đơn kế tiếp. Không có điểm cho khách vãng lai. Trừ điểm và lưu đơn trong cùng giao dịch; hủy đơn hoàn điểm đã dùng; ghi sổ duy nhất theo `(đơn hàng, loại nghiệp vụ)` để không tích điểm hai lần.

**Quan trọng:** Hệ thống hiện chưa kết nối API của hãng vận chuyển, do vậy tiến trình là **các mốc do quản trị xác nhận**, không phải vị trí bưu kiện trực tiếp. Thời gian giao mặc định là **dự kiến nội bộ 3 ngày sau đặt hàng**, quản trị có thể sửa. Để ngày giờ chính xác theo Việt Nam, cần cấu hình thời gian máy chủ và MySQL thống nhất `Asia/Ho_Chi_Minh` trước khi triển khai thật.

## Cách áp dụng an toàn trong Codespaces

Từ repository GitHub `24661016-pixel/mens-store`, chạy tại `/workspaces/mens-store`:

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:cap-nhat-theo-doi-diem-thuong/mens-commerce-addon.tar.gz > /tmp/mens-commerce-addon.tar.gz
mkdir -p /tmp/mens-commerce-addon
tar -xzf /tmp/mens-commerce-addon.tar.gz -C /tmp/mens-commerce-addon
python3 /tmp/mens-commerce-addon/install.py /workspaces/mens-store/mens-store --check
```

Chỉ khi đầu ra kết thúc bằng **KIEM TRA BAN VA THANH CONG**, sao lưu database MySQL trước khi chạy tiếp:

```bash
python3 /tmp/mens-commerce-addon/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
```

Nếu `BUILD SUCCESS`, chạy tiếp:

```bash
docker compose up -d --build web
python3 /tmp/mens-commerce-addon/verify.py
```

**Không chạy `docker compose down -v`** vì lệnh đó xóa volume có thể chứa dữ liệu MySQL. Không chạy cả `mvn spring-boot:run` và container web ở cùng cổng 8080. Không gửi thông tin trong `.env` lên chat.

## Kiểm thử thủ công sau khi áp dụng

- Mở cửa sổ ẩn danh, thêm sản phẩm size và số lượng, thanh toán **không đăng nhập**. Lưu URL tra cứu ở trang đặt thành công; mở lại sau khi đóng tab. Mã sai phải trả 404, URL đúng chỉ thấy trạng thái và tiến trình.
- Vào quản trị, đặt `Ngày giao dự kiến` và đổi trạng thái đơn ở các bước hiện có; kiểm tra từng mốc có giờ/ngày đúng, trạng thái giao chỉ đổi khi admin thao tác.
- Đăng nhập thành viên, tạo đơn có COD, chuyển đến hoàn tất sau khi giao và thu tiền. Xem số dư: cộng `floor(tổng thực trả / 20.000)` điểm **một lần**. Thử tải lại trang và không thay đổi số dư.
- Tạo đơn kế tiếp, nhập số điểm hợp lệ, đối chiếu tổng phải trả và giảm giá (`điểm × 500đ`). Thử điểm lớn hơn số dư, hoặc giảm quá 20%: phải bị từ chối.
- Hủy một đơn chưa giao có dùng điểm; kiểm tra điểm trả lại **một lần** và không tạo khoản thưởng cho đơn hủy.
- Thử khách vãng lai nhập trường `redeemPoints` trái phép trong POST: backend phải từ chối. Thử thành viên khác không truy cập được ví điểm của nhau.

## Phạm vi, dữ liệu và an toàn

- Tạo thêm 6 bảng bắt đầu bằng `mens_...` bằng `CREATE TABLE IF NOT EXISTS`; **không xóa hay cập nhật ngầm dữ liệu đơn cũ**. Dòng trạng thái trước khi cài không được bịa ngày; đơn cũ khi mở theo dõi chỉ có ảnh chụp trạng thái tại thời điểm bật.
- Liên kết tra cứu dùng HMAC-SHA256 với bí mật 256-bit ngẫu nhiên lưu trong MySQL, không thể đoán chỉ từ SĐT/mã đơn; khách cần giữ liên kết/mã tra cứu riêng. Cần HTTPS, `Referrer-Policy: no-referrer`, `Cache-Control: no-store`, giới hạn tần suất ở reverse proxy khi triển khai Internet.
- Điểm thưởng chỉ tính cho **đơn hoàn tất sau khi cài gói**; đơn lịch sử không tự cộng điểm. Không có tính năng đổi điểm thành tiền mặt, chuyển điểm qua tài khoản hay tích điểm cho khách vãng lai.
- Khi chương trình chuyển sang kinh doanh thực tế, cần xác nhận thời gian giao theo địa chỉ, quy tắc đổi/trả và tích hợp đơn vị vận chuyển/OTP hoặc gửi email mã tra cứu nếu muốn phục hồi liên kết đã mất. Bảng giỏ vãng lai 30 ngày là phạm vi nâng cấp riêng, không nằm trong gói này.

## Phục hồi

Installer in đường dẫn `SAO LUU: /home/.../mens-commerce-backup-...`. Nếu build thất bại, **không chạy deploy**; dùng bản sao lưu đó để khôi phục từng file đã thay đổi. Các file Java/HTML/CSS mới nằm trong `src/...` có thể xóa sau khi kiểm tra chúng thuộc đúng bản vá. Dữ liệu database mới không tự xóa vì tránh phá hủy dữ liệu.
## Vá tương thích OrderService có `placeInternal(...)` (04/12/2026)

Một số phiên bản mua hàng vãng lai trả về `new OrderReceipt(code,total,payment)` thay vì `paymentMethod`. Bộ cài nguyên gốc sẽ dừng với thông báo `thieu return new OrderReceipt` dù phương thức có tồn tại. Trước khi thực hiện `--check` / `--apply`, cập nhật bộ cài đã giải nén:

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:cap-nhat-theo-doi-diem-thuong/fix-order-receipt.py > /tmp/mens-commerce-addon/fix-order-receipt.py
python3 /tmp/mens-commerce-addon/fix-order-receipt.py /tmp/mens-commerce-addon/install.py
python3 /tmp/mens-commerce-addon/install.py /workspaces/mens-store/mens-store --check
```

Bản sửa chỉ cập nhật **script cài đặt** và lưu bản sao lưu; không chỉnh dự án Java, SQL, Docker trước khi thực hiện `--apply`. Có kiểm thử riêng cho cấu trúc `placeDirect() / placeInternal()` và biến `payment`, cũng như trường hợp `paymentMethod` cũ. Nếu bước kiểm tra vẫn báo lỗi khác phiên bản, **không ép cài**.
