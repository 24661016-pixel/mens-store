# Kích hoạt và đối chiếu tổng kho = tổng size trong MENS STORE

## Nguyên tắc

- Mỗi size là một dòng thực tế trong `mens_size_stock`.
- `san_pham.so_luong_ton` là **tổng tồn hiện tại**. Sau khi Admin nhập kho (V3/V5/V7), backend đặt tổng này bằng `SUM(mens_size_stock.quantity)` trong giao dịch.
- Khi khách đặt hàng, `OrderService.place()` trừ tổng trong `OrderRepository.decrementStock()` **và** trừ đúng size trong `MensSizeInventory.reserveForLine()`; cả hai thuộc **cùng transaction**. Không trừ lại khi duyệt hoặc giao đơn.
- Khi đơn được hủy hợp lệ, `OrderRepository.restock()` hoàn tổng, `MensSizeInventory.restoreForCanceledOrder()` hoàn đúng size, tránh hoàn trùng.
- Với sản phẩm chưa có phân bổ size, KHÔNG tự suy diễn số lượng từng size từ tổng. Phải kiểm kê và phân bổ đúng số tồn đang có, hoặc lần đầu nhập khi tổng đang 0.
- Không lấy số lượng trong đơn hàng làm tổng tồn kho.

## Kiểm tra (an toàn, chỉ đọc)

Trong **Codespaces Terminal**:

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:ops/dong-bo-kho/kich-hoat-dong-bo-kho.sh > /tmp/kich-hoat-dong-bo-kho.sh
bash /tmp/kich-hoat-dong-bo-kho.sh --check
```

Lệnh xem mã nguồn V3/V5/V7 có thật trong mã đang chạy không, và truy vấn MySQL để tìm sản phẩm có tổng không bằng tổng size. Nếu có `THIEU` hoặc `LECH`, phải điều tra trước khi bán hàng; không tự UPDATE MySQL.

## Kích hoạt phiên bản V7 khi đã đủ V3 + V5

Chỉ khi MySQL/Compose hoạt động bình thường, đã có migration V3 và mã nguồn V3 + V5:

```bash
bash /tmp/kich-hoat-dong-bo-kho.sh --apply
```

Kịch bản thực hiện: kiểm tra mã nguồn, bảng MySQL, đối chiếu tồn, tải V7 từ GitHub, kiểm tra `--check`, sao lưu MySQL, áp dụng V7, biên dịch Maven, build/restart web, kiểm tra lần nữa. Nếu một bước thất bại sẽ dừng ngay, không xóa Docker volume, không chỉnh SQL hay đơn hàng; bản sao lưu MySQL được lưu trong `backups/`. Trình cài V7 cũng sao lưu mã nguồn. Nếu Maven hoặc Docker build lỗi, file nguồn có thể đã được thay đổi nhưng container cũ không bị xóa; kiểm tra log và phục hồi từ bản sao lưu nếu cần.

**Không chạy `--apply` nếu thiếu nền V3/V5, Docker có lỗi `RWLayer`/`lease not found`, hoặc MySQL có sản phẩm `LECH`.** Khi thiếu bảng V3, phải xem và đối chiếu dữ liệu, sao lưu, sau đó triển khai V3 theo README riêng. Không có mã nào được phép tự tạo số lượng size giả.

## Kiểm thử nghiệp vụ

Trên môi trường thử nghiệm và sản phẩm đã phân bổ, giả sử size L = 10, các size khác = 21, tổng = 31:

1. Admin nhập thêm 5 L → L = 15; tổng = 36.
2. Khách đặt 2 L thành công → L = 13; tổng = 34. Size khác giữ nguyên.
3. Khi xác nhận đơn và giao hàng → L = 13; tổng = 34 (không trừ lần hai).
4. Nếu hủy hợp lệ trước khi giao → L = 15; tổng = 36 (hoàn một lần).
5. Làm mới website, API và mục Admin để xác nhận số khớp MySQL; không dùng đơn thật để thử nếu cửa hàng đang vận hành.

**Giới hạn:** Github connector có thể sửa repository nhưng không được phép điều khiển Terminal/MySQL trong Codespaces. Commit lên GitHub tự nó không triển khai website. Việc kích hoạt và đối chiếu sản phẩm thực tế cần chạy từ Codespaces.