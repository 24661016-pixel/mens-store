# MENS STORE — Giỏ hàng hiển thị tồn kho thực tế

Bản này thay thế phần **số lượng minh họa** trong demo giỏ hàng bằng dữ liệu lấy từ MySQL. Bộ cài có kiểm tra tương thích và tự sao lưu.

## Chức năng
- GET `/gio-hang/ton-kho/{id}`: đọc tổng số lượng hiện còn từ `san_pham.so_luong_ton`.
- Nếu đã tạo và phân bổ bảng `mens_size_stock`: trả số lượng từng size và cảnh báo nếu tổng và từng size không khớp.
- Nếu chưa có bảng hoặc chưa phân bổ: chỉ trả tổng tồn kho thật, không tạo số lượng size giả.
- Trên `/gio-hang` và drawer giỏ hàng trang chủ, hiển thị kho tổng, số lượng S/M/L/XL..., size hiện tại, nút Làm mới, cảnh báo khi muốn mua vượt tồn.
- Nếu trước đó đã cài popup chọn size, bản vá tự chuyển popup sang đọc cùng API mới.
- Không sửa cơ sở dữ liệu, giá sản phẩm, tài khoản, số lượng đơn hàng, mã vận đơn hoặc chức năng thanh toán.

**File ZIP** chứa `README.md`, `TEST_REPORT.md`, `install.py`, `rollback.py`, 1 controller Java, CSS/JS và các kiểm thử.

## Cài vào Terminal Codespaces

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:nang-cap-gio-hang-ton-kho-thuc-te/mens-cart-stock-live.zip > /tmp/mens-cart-stock-live.zip
mkdir -p /tmp/mens-cart-stock-live
unzip -oq /tmp/mens-cart-stock-live.zip -d /tmp/mens-cart-stock-live
python3 /tmp/mens-cart-stock-live/install.py /workspaces/mens-store/mens-store --check
```

Chỉ khi `CHECK OK`:

```bash
python3 /tmp/mens-cart-stock-live/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
```

**Chỉ khi `BUILD SUCCESS`, Docker khỏe và MySQL đang hoạt động** mới build/restart:

```bash
docker compose build web
docker compose up -d --no-build web
```

Sau đó mở `/gio-hang`, xem tồn kho và bấm Làm mới. Có thể kiểm tra JSON ở `/gio-hang/ton-kho/6` (id=6 chỉ là ví dụ) khi đủ quyền.

## Kiểm thử và giới hạn
- Đạt: Java 21 với Spring/JDBC giả lập; trường hợp có/chưa có size, tổng lệch, sản phẩm ẩn; kiểm tra cú pháp JS/Python; cài, chạy lại, rollback, chống ghi đè trên ZIP MENS STORE 2.1.1.
- **Chưa** kiểm thử trực tiếp Maven/MySQL/Thymeleaf trên Codespaces người dùng vì công cụ GitHub hiện tại không truy cập được terminal.
- Nếu Docker còn lỗi `RWLayer unexpectedly nil` hoặc `lease not found`, không tiếp tục build và **không xóa volume MySQL**.
- File `mens-store-demo-gio-hang(1).html` do người dùng đính kèm chứa `window.fetch` giả dữ liệu: không đưa đoạn này vào website thật.
