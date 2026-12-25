# MENS STORE
## Bản cuối kỳ V14

Mở [mens-store](mens-store/) để chạy ứng dụng hoàn chỉnh. Xem [hướng dẫn cài đặt](mens-store/README.md), [kịch bản demo](mens-store/DEMO.md) và [Postman](mens-store/mens-store.postman_collection.json). Các gói cũ chỉ dùng để tham khảo.

## Kiểm thử tích hợp

Dùng Java 21, Maven, Python 3.10 trở lên và Docker. Chạy từ thư mục gốc của nhánh này. Đặt JAVA_HOME trỏ đến JDK 21.

    mvn -f mens-store/pom.xml package
    python3 mens-store-v14/verify.py mens-store

Bộ kiểm thử tự mở MySQL và ứng dụng trên cổng tạm, kiểm tra cả khi khởi động lại và khi tải ảnh. Để chạy thêm bộ Postman, cài Newman rồi đặt biến môi trường NEWMAN bằng đường dẫn đến tệp thực thi newman trước khi chạy Python. Mọi thao tác ghi của bộ kiểm thử diễn ra trên dữ liệu tạm.

## Cấu hình thanh toán

**Ngân hàng chuyển khoản thống nhất: Vietcombank (VCB), BIN VietQR `970436`.**

Từ bản V10, MENS STORE chỉ cho phép tạo hướng dẫn chuyển khoản VietQR khi ngân hàng nhận là Vietcombank và chủ cửa hàng đã xác nhận **số tài khoản, tên chủ tài khoản Vietcombank thật**. Tuyệt đối không dùng lại số tài khoản Sacombank hay số tài khoản mặc định chưa xác minh. Nếu cấu hình cũ chưa đổi, hình thức chuyển khoản phải tạm khóa; COD vẫn hoạt động.

**[Mã nguồn và hướng dẫn triển khai V10](./thong-nhat-vietcombank-v10/README.md)** · [Mã nguồn bộ kích hoạt](./thong-nhat-vietcombank-v10/install.py) · [Cấu hình tài khoản](./thong-nhat-vietcombank-v10/configure_vietcombank.py)

Bản V14 đã có toàn bộ mã Maven trong thư mục mens-store. Các script cũ dành cho những phiên bản trước. Cài mới theo hướng dẫn V14 ở đầu trang.

Giữ nguyên quy trình xác nhận tiền về tài khoản bởi Admin; mã QR không phải bằng chứng đã thanh toán. Kiểm tra các đơn chuyển khoản cũ đang chờ trước khi chuyển cấu hình, không chỉnh sửa lịch sử giao dịch.
