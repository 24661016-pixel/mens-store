# Báo cáo kiểm tra V9 (môi trường mô phỏng)

- Java 21 + Spring/ZXing signature stubs: PASS.
- CRC NAPAS static vector `F4E5`, dynamic vector `A938`: PASS.
- Đường gọi `BankTransferService.createQrUrl(...)` trả SVG data URI: PASS.
- SVG tự tạo chứa chỉ thuộc tính tọa độ, không chèn tài khoản vào markup: PASS.
- Mã QR thử nghiệm bằng thư viện Python `qrcode`, OpenCV giải mã lại chuỗi TLV: PASS.
- Bộ cài preflight không sửa file; `--apply` tạo backup; chạy lại không trùng; V8 tương thích; từ chối URL QR đã tùy chỉnh: PASS.
- Maven thực sự với ZXing, Thymeleaf, Docker, Codespaces/website, ngân hàng quét: NOT TESTED trong môi trường hiện tại.
- Không thay đổi số tài khoản, tên chủ tài khoản, phương thức xác nhận đã thu tiền, bảng SQL hoặc số lượng tồn kho.
