# MENS STORE
## Bản cuối kỳ V14

Mở [mens-store](mens-store/) để chạy ứng dụng hoàn chỉnh. Xem [hướng dẫn cài đặt](mens-store/README.md), [kịch bản demo](mens-store/DEMO.md) và [Postman](mens-store/mens-store.postman_collection.json). Các gói cũ chỉ dùng để tham khảo.


**Ngân hàng chuyển khoản thống nhất: Vietcombank (VCB), BIN VietQR `970436`.**

Từ bản V10, MENS STORE chỉ cho phép tạo hướng dẫn chuyển khoản VietQR khi ngân hàng nhận là Vietcombank và chủ cửa hàng đã xác nhận **số tài khoản, tên chủ tài khoản Vietcombank thật**. Tuyệt đối không dùng lại số tài khoản Sacombank hay số tài khoản mặc định chưa xác minh. Nếu cấu hình cũ chưa đổi, hình thức chuyển khoản phải tạm khóa; COD vẫn hoạt động.

**[Mã nguồn và hướng dẫn triển khai V10](./thong-nhat-vietcombank-v10/README.md)** · [Mã nguồn bộ kích hoạt](./thong-nhat-vietcombank-v10/install.py) · [Cấu hình tài khoản](./thong-nhat-vietcombank-v10/configure_vietcombank.py)

**Lưu ý:** Repository này chứa mã tham chiếu và các bộ vá. Mã ứng dụng đang chạy trong GitHub Codespaces cần được cập nhật bằng script từ Terminal của chính Codespace; chỉ commit GitHub không tự thay đổi website hoặc MySQL. Các thư mục V8/V9 là bản vá lịch sử, còn quyết định ngân hàng nhận tiền hiện hành là Vietcombank V10.

Giữ nguyên quy trình xác nhận tiền về tài khoản bởi Admin; mã QR không phải bằng chứng đã thanh toán. Kiểm tra các đơn chuyển khoản cũ đang chờ trước khi chuyển cấu hình, không chỉnh sửa lịch sử giao dịch.
