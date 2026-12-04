# MENS STORE – Mã theo dõi nội bộ và tra cứu khách vãng lai

**Đã xây dựng bộ vá, chưa triển khai trên Codespaces đang chạy.**

## Chức năng

- **Mã đơn MS...**: OrderService đã tạo tự động khi khách đặt; bộ này không đổi mã đơn.
- **Mã theo dõi MT-... của MENS STORE**: Sau khi Admin chọn GHN, GHTK hoặc Viettel Post và bấm tạo mã, hệ thống cấp một mã ngẫu nhiên duy nhất, lưu MySQL, hiển thị ở trang chi tiết. Tác vụ 60 giây cũng tự bổ sung mã cho các đơn DA_XAC_NHAN/DANG_GIAO đã có hãng hợp lệ và chưa có mã.
- **Không tạo mã vận đơn hãng giả.** Trường `carrier_tracking` chỉ dành cho mã thật do API/hãng cấp; mã MT- chỉ dùng trên website MENS STORE.
- **Tra cứu không cần tài khoản**: `/tra-cuu-don` yêu cầu *mã đơn + số điện thoại đặt hàng*, trả trạng thái, ngày giờ, hãng, ETA, mã theo dõi nội bộ, lịch sử mốc; không hiển thị địa chỉ, họ tên, ghi chú hay chi tiết sản phẩm. 12 lượt kiểm tra / 15 phút / IP trong bộ nhớ.
- **Đường dẫn truy cập**: bổ sung lối vào từ `/theo-doi`, trang chủ và footer nếu đoạn mã tương thích. Không chỉnh đăng nhập, giỏ hàng, điểm thưởng, tồn kho hoặc thanh toán.

## Cài trong TERMINAL GitHub Codespaces

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:cap-nhat-ma-theo-doi-noi-bo/mens-tracking-guest.zip > /tmp/mens-tracking-guest.zip
mkdir -p /tmp/mens-tracking-guest
unzip -oq /tmp/mens-tracking-guest.zip -d /tmp/mens-tracking-guest
python3 /tmp/mens-tracking-guest/install.py /workspaces/mens-store/mens-store --check
```

Sau khi `CHECK OK. NOTHING MODIFIED.` và đã **sao lưu MySQL**:

```bash
python3 /tmp/mens-tracking-guest/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# CHỈ khi BUILD SUCCESS:
docker compose up -d --build web
python3 /tmp/mens-tracking-guest/verify.py /workspaces/mens-store/mens-store
```

**Không dán các lệnh Terminal vào file Java.** Không chạy `docker compose down -v`. Nếu preflight dừng vì file tùy chỉnh hoặc khác phiên bản, không ép cài.

## Kiểm thử

Có `README.md`, `TEST_REPORT.md` trong ZIP. Đã biên dịch 5 lớp Java mới với stub Spring/JDBC (Java 21); thử tạo mã một lần, lịch sử không trùng, không ghi đè mã vận đơn hãng, tra cứu sai mã/SĐT không lộ thông tin, giới hạn lượt, hai phiên bản template, kiểm tra CSRF, quyền Admin, cú pháp JS và bộ cài. **Chưa biên dịch Maven / chạy MySQL / kiểm thử giao diện thực tế trong Codespace**, cần xác nhận trước khi dùng đơn thật.

Muốn **tra cứu chỉ bằng số điện thoại** cần tích hợp OTP gửi SMS và xác minh quyền sở hữu số điện thoại. Muốn **mã vận đơn chính thức** cần tài khoản và API của hãng, không thể tự phát hành mã GHN/GHTK/Viettel Post.
