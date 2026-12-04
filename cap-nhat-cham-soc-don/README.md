# MENS STORE — Nâng cấp chi tiết đơn hàng, hủy đơn, trả hàng, đánh giá và avatar

## Chức năng

- **Admin**: `/quan-tri/don-hang` → nhấn **Xem / xử lý** mở `/quan-tri/don-hang/{id}/xu-ly`, có danh sách hàng, người nhận, trạng thái, cập nhật đơn, thanh toán và vận chuyển. Đường chi tiết cũ tự chuyển về trang mới để tránh lỗi giao diện từ bản mở rộng cũ. Nếu phần vận chuyển tạm lỗi, vẫn xem được chi tiết đơn cơ bản.
- **Khách có tài khoản**: ở `/tai-khoan/don-hang/{code}/cham-soc` có chức năng hủy đơn đang chờ xác nhận (chọn lý do), trả hàng trong **7 ngày sau khi giao thành công**, đánh giá sản phẩm đã nhận, và đọc phản hồi của quản trị.
- **Khách chưa đăng nhập**: dùng liên kết tra cứu bảo mật hiện có `/theo-doi/{code}/{key}` → Chăm sóc đơn để hủy/trả/đánh giá **của đúng đơn**. Không dùng số điện thoại làm khóa truy cập.
- **Admin hỗ trợ**: `/quan-tri/ho-tro-khach-hang`, duyệt đánh giá, tiếp nhận và phản hồi trả hàng. Phê duyệt trả hàng **không tự hoàn tiền/nhập kho**; nhân viên phải xác nhận sản phẩm và đối soát thanh toán.
- **Ảnh đại diện**: `/tai-khoan/anh-dai-dien`; upload JPEG/PNG ≤1 MB, kiểm tra nội dung file, giới hạn kích thước, chuẩn hóa ảnh 320×320 PNG, lưu theo tài khoản trong MySQL, chỉ chủ tài khoản xem được.
- **Đánh giá trên trang sản phẩm**: chỉ đánh giá từ các đơn hoàn tất và được quản trị duyệt.

## Quy tắc nghiệp vụ

- Khách chỉ tự hủy ở trạng thái `CHO_XAC_NHAN` (transaction + SQL row lock). `DA_XAC_NHAN`, `DANG_GIAO`, `HOAN_TAT`, `DA_HUY` đều không tự hủy được.
- Lý do hủy là lựa chọn bắt buộc; giao dịch hủy sử dụng `OrderService.changeStatus` cũ, nên hoàn tồn kho và điểm thưởng theo nghiệp vụ hiện có.
- Trả hàng chỉ cho `HOAN_TAT` và ngày giao được ghi vào `mens_order_events` trong 7 ngày gần nhất; đơn cũ thiếu mốc giao không bị suy đoán ngày — cần nhân viên kiểm tra thủ công.
- Trả hàng có vòng xử lý: `MOI` → `DANG_XU_LY` / `CHAP_NHAN` / `TU_CHOI`; `DANG_XU_LY` → `CHAP_NHAN` / `TU_CHOI`; `CHAP_NHAN` → `HOAN_THANH`. Từ chối bắt buộc nêu lý do tối thiểu 10 ký tự.
- Đánh giá chỉ sau khi đơn `HOAN_TAT`, sản phẩm phải thực sự thuộc đơn; tối đa một đánh giá trên mỗi sản phẩm mỗi đơn. Quản trị phải duyệt để đánh giá được công khai.
- Không thay đổi bảng `don_hang`, `tai_khoan`, `gio_hang`, không chỉnh giá, chuyển khoản, ví điểm hoặc bảo vệ admin. Schema mới gồm ba bảng cộng thêm: `mens_care_requests`, `mens_product_reviews`, `mens_customer_avatars` (`CREATE TABLE IF NOT EXISTS`).

## Cài đặt trong GitHub Codespaces

> **Quan trọng:** Mã nguồn thực tế của ứng dụng ở `/workspaces/mens-store/mens-store` không được kết nối trực tiếp với GitHub API của trợ lý. Cần chạy các lệnh này trong Terminal. Bắt buộc sao lưu MySQL trước lần chạy ứng dụng mới vì migration tạo bảng bổ sung.

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:cap-nhat-cham-soc-don/mens-care-upgrade.zip > /tmp/mens-care-upgrade.zip
mkdir -p /tmp/mens-care-upgrade
unzip -oq /tmp/mens-care-upgrade.zip -d /tmp/mens-care-upgrade
python3 /tmp/mens-care-upgrade/install.py /workspaces/mens-store/mens-store --check
# Chỉ sau khi hiện KIEM TRA THANH CONG
python3 /tmp/mens-care-upgrade/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ sau khi BUILD SUCCESS:
docker compose up -d --build web
```

Không dùng `docker compose down -v` vì sẽ xóa volume MySQL nếu có.

## Thử nghiệm sau cài

1. Đăng nhập admin → `/quan-tri/don-hang`, bấm **Xem / xử lý** cho cả đơn chờ, đơn đã hủy, đơn hoàn tất; phải mở được mã đơn, người nhận, tiền và trạng thái.
2. Đăng nhập khách → mở đơn `CHO_XAC_NHAN` → Hỗ trợ đơn → chọn lý do → hủy; trạng thái chuyển `DA_HUY`, tồn kho được hoàn và lý do xuất hiện trong admin.
3. Tạo đơn `DANG_GIAO` → khách không có nút hủy và POST hủy bị từ chối ngay cả khi tự gửi yêu cầu HTTP.
4. Dùng liên kết guest có mã tra cứu hợp lệ để xem và hủy đơn guest `CHO_XAC_NHAN`. Link sai phải 404 / bị từ chối.
5. Hoàn tất đơn và ghi event giao → yêu cầu trả hàng trong 7 ngày; admin xem yêu cầu, chấp nhận/từ chối với lý do; khách thấy phản hồi.
6. Đánh giá một sản phẩm thực mua → đánh giá chờ duyệt → admin duyệt → hiển thị trên trang chi tiết sản phẩm. Không thể đánh giá sản phẩm ngoài đơn và không gửi trùng.
7. Khách đăng nhập upload ảnh JPEG/PNG → ảnh hiện trên trang quản lý avatar, không xem được từ tài khoản khác.
8. Kiểm thử lại luồng mua không đăng nhập, chọn size, thêm giỏ, COD/chuyển khoản, tích điểm; đây là phần hồi quy cần chạy trên MySQL thật.

## Đã kiểm thử ở môi trường dựng lại

- `javac --release 21` với stub Spring/JDBC: **đạt** (kiểm tra mã Java và kiểu tham chiếu, không thay thế Maven thật).
- Kiểm thử hành vi mô phỏng: chống hủy khi đơn đã xác nhận/đang giao, kiểm tra chủ đơn/mã khách, chỉ trả hàng trong 7 ngày, kiểm tra đánh giá chỉ sau giao và đúng sản phẩm: **đạt**.
- Kiểm thử bộ cài: `--check` không ghi file, kiểm tra phân quyền ADMIN, áp dụng và chạy lại không sửa trùng, giữ các file tùy chỉnh hiện có: **đạt**.
- Kiểm tra HTML, CSS: **đạt** (parser tĩnh).
- **Chưa kiểm chứng** Maven, Thymeleaf, Docker và giao dịch MySQL đang chạy trong Codespace của người dùng. Cần hoàn thành thử nghiệm trên trước khi dùng với đơn hàng thật.

## Sao lưu và hoàn nguyên

Bộ cài tạo bản sao các file gốc tại `$HOME/mens-care-backup-...` trước khi chỉnh. Khi gặp lỗi biên dịch, không khởi động lại Docker. Có thể chép lại các file gốc từ thư mục backup và xóa các file mới được thêm bởi bộ này. **Không xóa ba bảng mới nếu chúng đã có dữ liệu từ người dùng**.