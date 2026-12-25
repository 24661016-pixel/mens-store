# mens-store V13.12 · Đơn đã hủy và đổi trả

Ở bản cuối kỳ V14, **Quản trị → Đơn hàng** và **Tài khoản → Đơn hàng của tôi** có ba nhóm riêng. Mỗi đơn thuộc một nhóm. Trang tổng quan và báo cáo vẫn tính theo trạng thái giao hàng và các khoản hoàn thực tế.

- **Đơn mua** gồm các đơn chưa bị hủy và chưa có yêu cầu đổi trả.
- **Đơn đã hủy** hiển thị sản phẩm, lý do và thời điểm hủy. Chọn **Người hủy → Khách đã hủy** để xem riêng đơn có phiếu hủy từ khách. Đơn thiếu phiếu vẫn tra cứu được, không suy đoán người hủy.
- **Đổi trả** giữ cả yêu cầu đã hoàn tất và đã từ chối. Quản trị viên có thể tìm theo mã đơn, tên hoặc số điện thoại người nhận, lọc hình thức và trạng thái, mở **Xử lý yêu cầu** để phản hồi.
- **Đánh giá** có trang duyệt riêng trong quản trị.

Trong vòng 3 ngày từ lúc giao thành công, khách có thể chọn đổi hoặc trả một lần cho mỗi đơn, nhập số lượng từng sản phẩm và mô tả nhu cầu. Để đổi hàng, hãy ghi mẫu và size mong muốn. Khách mua không đăng nhập dùng liên kết tra cứu riêng của đơn.

Sau khi duyệt, cửa hàng xác nhận đã nhận hàng rồi xác nhận đã đổi hàng hoặc ghi nhận khoản tiền đã thực hoàn cho khách. Việc giao hàng thay thế, điều chỉnh tồn kho và gửi tiền do cửa hàng thực hiện riêng. Chức năng ghi nhận hoàn tiền chỉ áp dụng cho phiếu trả hàng đủ điều kiện. Phần đổi trả không thay đổi cách xử lý tồn kho khi hủy đơn.

Bộ cài dùng được cho cả mã V13 và bản cuối kỳ V14. Với cửa hàng V14, bản cập nhật giữ phần lọc giá, phân trang, quản trị, AI, liên hệ và các tính năng đã có. Hướng dẫn khôi phục V13 cũ bên dưới chỉ áp dụng cho cửa hàng V13.

## Khôi phục tài khoản khách hàng

Ở trang đăng nhập hoặc cửa sổ đăng nhập trên trang chủ, chọn **Quên mật khẩu?**. Nhập email đã đăng ký, nhập mã 6 số trong cùng trình duyệt rồi chọn mật khẩu mới và đăng nhập lại. Mã có hiệu lực 10 phút. Có thể yêu cầu gửi lại sau 60 giây, tối đa 3 yêu cầu mỗi địa chỉ và 8 yêu cầu mỗi IP trong 15 phút. Sau 5 lần nhập sai, cần yêu cầu mã mới. Đổi mật khẩu thành công sẽ thu hồi mã còn lại và các phiên khách cũ. Nếu đã từng nhận đường dẫn khôi phục, hãy yêu cầu mã mới.

Ứng dụng dùng bảng `password_reset_tokens` hiện có để lưu giá trị băm kết hợp với một chuỗi ngẫu nhiên riêng chỉ nằm trong phiên máy chủ. Mã không nằm trên URL. Việc gửi qua SMTP chạy riêng với hàng đợi giới hạn. Khi chưa bật gửi thư, nút gửi tạm khóa. Tài khoản lạ, đã khóa hoặc địa chỉ nội bộ không nhận thư. Phản hồi không xác nhận một địa chỉ có tài khoản hay không.

### Cấu hình Gmail một lần trong Codespaces

1. Dùng một Gmail do cửa hàng quản lý. Bật [Xác minh 2 bước](https://myaccount.google.com/security), tạo [mật khẩu ứng dụng](https://myaccount.google.com/apppasswords) tên MENS STORE. Tài khoản tổ chức có thể bị giới hạn tính năng này.
2. Trong Terminal của Codespaces, chạy `python3 /workspaces/mens-store/mens-store/cau-hinh-gmail.py`. Nhập Gmail và mật khẩu ứng dụng gồm 16 ký tự trong lời nhắc ẩn. Không dán mật khẩu vào dòng lệnh, cuộc trò chuyện hay GitHub.
3. Công cụ kiểm tra Gmail qua STARTTLS trên cổng 587 trước khi cập nhật 7 biến `MAIL_` trong `.env` với quyền 600. Công cụ kiểm tra cấu hình khác vẫn giữ nguyên, chỉ tạo lại dịch vụ web và tự khôi phục khi kiểm tra web thất bại. Nếu cần kiểm tra kết nối mà không đăng nhập hoặc ghi cấu hình, thêm tùy chọn `--kiem-tra`.
4. Sau khi hiện **GMAIL OK**, kiểm tra với một tài khoản thử có địa chỉ nhận thư do bạn quản lý. Kiểm tra thư rác nếu cần. Không chia sẻ mã. Đổi email đăng nhập trong hồ sơ cũng dùng tài khoản gửi này.

**V13.11 OK** xác nhận đã cài tính năng. Việc vận chuyển thư bên ngoài còn phụ thuộc vào cấu hình Gmail, mạng và hộp thư nhận.

## Điểm mới trong V13.10 trên bản cuối kỳ V14

- Vào **Quản lý sản phẩm** để xem toàn bộ mẫu, kể cả mẫu ẩn. Một mẫu được tô đỏ khi tổng tồn hoặc bất kỳ size đã phân bổ nào còn từ 0 đến 9. Số 0 màu đỏ đậm là hết hàng. Mức 10 đã đủ. Có thể lọc **Cần bổ sung**, **Tổng dưới 10**, **Hết hàng**, **Size dưới 10**, **Chưa chia size** kết hợp với tên, mã, giá và danh mục.
- **Tổng quan** và **Báo cáo AI** hiển thị 4 mẫu ưu tiên kèm nút **Xem tất cả**. Cả ba màn hình hỗ trợ **Sửa tồn** → nhập số lượng hiện có theo từng size → kiểm tra tổng mới và lý do → **Lưu tồn kho**. Điền số sau khi kiểm kê, ví dụ còn 9 và vừa nhập 6 thì điền 15. Bảng tự cập nhật mỗi phút khi đang mở và tạm dừng khi đang sửa.
- Mẫu chưa phân bổ có nút **Chia size**. Lần đầu cần chia đủ tổng nếu đã có tồn. Nếu còn đơn cũ có thể hủy, cần xử lý đơn trước. Với dữ liệu không khớp, chọn **Đối chiếu kho**. Máy chủ kiểm tra tổng và từng size tại thời điểm lưu, ghi lịch sử thay đổi và từ chối ghi đè nếu kho vừa thay đổi.
- Cảnh báo theo ngưỡng hoạt động cả khi chưa có đơn. Mô hình K-means cục bộ phân nhóm mẫu đang bán theo tồn và số bán trong 28 ngày trọn vẹn gần nhất, theo ngày đặt đơn giờ Việt Nam, chỉ tính đơn đã hoàn tất và đã thanh toán. Hồi quy tuyến tính 4 tuần dự báo doanh số 7 ngày tới khi size có bán trong ít nhất 3 tuần. Mức đề xuất cho size thiếu là phần cần thêm để đạt 10 hoặc dự báo nếu cao hơn. Chức năng này không cần khóa API, không gửi thông tin khách hàng ra ngoài và không tự nhập kho.

## Điểm mới trong V13.9

- Chọn **Trang chủ** trên thanh phía trên ở hồ sơ, đơn hàng và các trang tài khoản để quay lại mua sắm.
- Trong **Hồ sơ của tôi**, nhấn **Thay đổi** bên cạnh số điện thoại, nhập số mới và mật khẩu hiện tại. Chấp nhận số 10 chữ số hoặc đầu +84, kiểm tra trùng và không gửi SMS. Các đơn đã đặt giữ nguyên thông tin người nhận.
- Khi đổi email đăng nhập, nhập mật khẩu và xác nhận mã 6 chữ số gửi tới địa chỉ mới. Mã dùng được một lần trong 10 phút, giới hạn 5 lần thử và chờ 60 giây để gửi lại. Khi thành công, đăng nhập lại bằng email mới. Hệ thống vô hiệu hóa đường dẫn đặt lại mật khẩu cũ và thử gửi thông báo về email cũ.
- Tính năng email dùng dịch vụ gửi thư của cửa hàng. Kiểm tra cấu hình SMTP hiện có qua `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH` và `MAIL_STARTTLS`. Nếu không thể gửi mã, email cũ vẫn có hiệu lực. Không đưa mật khẩu email hay tệp cấu hình lên Git. Bản này lưu mã đã băm trong bộ nhớ một máy chủ. Khi khởi động lại, cần yêu cầu mã mới.
- Với bản cuối kỳ V14 có phần chăm sóc đơn, vào **Đơn hàng → Hủy / Trả hàng / Đánh giá** để chọn số lượng từng sản phẩm và size. Hạn là 72 giờ tính từ mốc giao thành công theo giờ Việt Nam. Mỗi đơn có một yêu cầu, có thể chọn nhiều món. Đơn thiếu mốc giao không được tự đoán ngày giao. Phiếu cũ thiếu chi tiết được ghi rõ.
- **Xuất hóa đơn** hiện cho đơn đã xác nhận thu tiền và chưa hủy. Khách dùng đơn của mình hoặc liên kết theo dõi riêng. Quản trị viên mở chi tiết đơn hay cột **Hóa đơn** trong bảng doanh thu. Chọn **In hóa đơn** hoặc **Tải PDF** để nhận phiếu bán hàng nội bộ. PDF tải trực tiếp là ảnh từng trang A4. Có thể dùng chức năng in của trình duyệt để lưu văn bản. Phiếu này không thay thế hóa đơn GTGT.
- Bản khởi đầu cũ chưa có mô-đun chăm sóc đơn và tra cứu riêng chỉ nhận phần tài khoản của đợt nâng cấp này.

## Mua hàng sau khi đăng nhập

- Đăng nhập từ trang chủ hoặc `/tai-khoan/dang-nhap` đều đưa khách về `/`. Nếu đã đăng nhập, mở lại trang đăng nhập khách cũng trở về trang chủ. Tài khoản có quyền quản trị vẫn vào `/quan-tri` sau khi đăng nhập.
- Ở góc trên bên phải, chọn **Sản phẩm** để xem bộ sưu tập, **Đơn hàng** để theo dõi đơn đã mua hoặc **Giỏ hàng** để mở giỏ. Trên điện thoại, ba nút có biểu tượng áo, hộp hàng và túi mua sắm.
- Chọn ảnh đại diện để mở **Hồ sơ của tôi**, **Điểm thưởng** hoặc **Đăng xuất**. Điểm thưởng và đổi ảnh hiện khi cửa hàng đã cài chức năng tương ứng.
- Trong **Hồ sơ của tôi**, chọn biểu tượng máy ảnh để đổi ảnh, **Chỉnh sửa** để cập nhật thông tin hoặc **Đổi mật khẩu** để đổi mật khẩu. Bản cũ chưa có chức năng chỉnh sửa sẽ chỉ hiện những thao tác đã hỗ trợ.

## Tìm nhanh trên Trang chủ và Bộ sưu tập

Gõ tên, mã hàng hoặc danh mục, chẳng hạn `áo thun đen`, `ao so mi` hay `SP-002`. Có thể gõ không dấu, viết hoa hoặc đổi thứ tự từ. Nếu không tìm thấy tên, mã hay danh mục phù hợp, hệ thống thử tìm cụm từ trong mô tả.

- Trên trang chủ, ô tìm kiếm luôn hiện cả khi thu gọn menu điện thoại. Gõ từ khóa để tìm trên toàn cửa hàng và lọc lưới sản phẩm. Chỉ sản phẩm và danh mục đang hiển thị mới được tìm thấy.
- Chọn một trong tối đa 5 gợi ý kèm ảnh, tên, mã và giá để vào trang chi tiết. Có thể dùng phím ↑ hoặc ↓ rồi nhấn Enter. Nhấn Esc để đóng gợi ý.
- Nhấn Enter khi chưa chọn gợi ý hoặc bấm **Xem tất cả kết quả** để đến `/san-pham`. Trong Bộ sưu tập, kết quả và gợi ý theo danh mục đã chọn. Bấm **Tất cả mẫu** để mở rộng phạm vi. Bấm **Xóa từ khóa** để giữ danh mục, cách sắp xếp và khoảng giá đang chọn. Trên V14, có thể bấm **Xóa bộ lọc** để đặt lại tất cả. Kết quả tính trên toàn bộ sản phẩm phù hợp trước khi chia trang, mỗi trang tối đa 12 sản phẩm.
- Khi trình duyệt tắt JavaScript, vẫn có thể gửi từ khóa bằng biểu mẫu. Tìm kiếm không ghi dữ liệu vào kho, đơn hàng hoặc báo cáo.

## Tạo báo cáo sản phẩm

Mở **Admin → Báo cáo** hoặc `/quan-tri/bao-cao`. Chọn **Cửa hàng** hoặc **Dữ liệu mẫu**, chọn ngày, tháng, năm hoặc khoảng ngày, rồi bấm **Tạo báo cáo**. Bấm **Xuất Excel** để tải bảng tổng hợp từng mặt hàng và bảng chi tiết theo ngày của toàn kỳ. Ô tìm kiếm chỉ lọc bảng đang xem.

- **Chi tiết theo ngày** gồm ngày đặt, tên, mã, size, số lượng, giá gốc, thuế đầu vào trên mỗi sản phẩm, giá bán bình quân, lãi mỗi sản phẩm, doanh thu và tổng lãi. Ngày dưới giá gốc là ngày của phiếu nhập dùng để ước tính.
- **Theo mặt hàng** cộng số lượng đã bán, doanh thu và phần lãi tính được của từng mã hàng.
- **Thử giảm giá** so sánh giá bán và lãi mỗi sản phẩm khi giảm 20%, 25% và 30% từ giá niêm yết. Thử giá không tạo khuyến mãi hay thay đổi giá web.

Chế độ **Dữ liệu mẫu** mặc định mở tháng 12/2026. Tệp nội bộ `profit-sample.tsv` chứa 20 mã, giá niêm yết từ danh mục, giá nhập và số lượng minh họa. Thuế đầu vào giả định 8% được làm tròn đến đồng trên từng sản phẩm. 60 dòng bán mẫu gồm 436 sản phẩm, doanh thu 97.435.050 ₫, vốn của hàng đã bán 67.024.800 ₫, lãi gộp 30.410.250 ₫. Cả 20 mã có lãi trước chi phí khác khi giảm 30%. Số liệu này chỉ để thử báo cáo và không được ghi vào đơn hàng, tồn kho hay doanh thu thật.

Chế độ **Cửa hàng** dùng đơn hoàn tất đã xác nhận thu theo ngày đặt. Giá trị từng dòng gồm phần giảm giá và phí giao hàng phân bổ như ở Doanh thu. Đơn giá bình quân và lãi mỗi sản phẩm làm tròn đến đồng, tổng lãi dùng giá trị dòng chính xác. Ước tính vốn theo phiếu gần nhất đến ngày đặt cho đúng size hoặc phiếu tổng kho mới hơn. Nếu thiếu, báo cáo giữ doanh thu và chỉ cộng lãi những dòng có đủ vốn. Khi thử giảm giá, hệ thống chọn mức vốn cao nhất trong các size có phiếu gần nhất đến cuối kỳ, kết hợp giá bán hiện tại.

Lãi gộp trên báo cáo sản phẩm chưa trừ tiền hoàn, chi phí vận hành hay chi phí khác. Khoản hoàn vẫn ghi theo đơn. Đối chiếu các món khách chọn tại **Doanh thu theo khách hàng**. Mức lãi trong ví dụ không đảm bảo lãi thực tế.

## Lập phiếu nhập

1. Mở **Nhập hàng → Tạo phiếu nhập**. Điền ngày thực nhập, nhà cung cấp, số hóa đơn và ghi chú nếu có. Ngày nhập không được sau hôm nay theo giờ Việt Nam.
2. Chọn sản phẩm đang bán. Nếu có quản lý size, nhập riêng mỗi size một dòng. Nếu hiện **Tổng kho**, phiếu chỉ cộng tổng tồn. Có thể mở **Tồn theo size** để phân bổ tồn cũ trước, sau đó tải lại trang nhập hàng.
3. Nhập số lượng, giá gốc chưa gồm thuế, thuế suất theo hóa đơn (0 nếu không có) và giá bán dự kiến. Nhấn **Thêm dòng** để nhập nhiều mẫu hoặc size, tối đa 100 dòng. Gộp số lượng nếu trùng mẫu và size.
4. Kiểm tra tiền thuế, vốn và lãi trước khi bấm **Lưu phiếu và cộng tồn**. Chỉ tích **Cập nhật giá bán trên website theo phiếu** nếu muốn đổi giá công khai. Khi đó mọi size của cùng mẫu phải có cùng giá bán.
5. Hệ thống lưu cả phiếu và cập nhật tồn trong cùng giao dịch. Số hóa đơn nếu có phải duy nhất trong từng nhà cung cấp. Gửi lại cùng mã xác nhận không cộng kho lần nữa. Mở mã phiếu trong lịch sử để xem nhà cung cấp, số hóa đơn và ghi chú.

Thuế của một sản phẩm được tính bằng giá gốc nhân thuế suất, làm tròn đến đồng. Giá vốn gồm giá gốc và khoản thuế này. Lãi dự kiến mỗi sản phẩm bằng giá bán trừ giá vốn. Biên lãi chia lãi dự kiến cho giá bán. Ví dụ minh họa với giá gốc 120.000 ₫, thuế 8% và giá bán 219.000 ₫ cho giá vốn 129.600 ₫ và lãi dự kiến 89.400 ₫ mỗi chiếc.

Giá bán cả lô và lãi dự kiến giả định bán hết theo giá ghi trên phiếu, chưa tính giảm giá hay chi phí vận hành. Báo cáo giữ nguyên giá trên phiếu khi thay giá bán về sau. Không tự gán giá vốn cho đơn cũ hoặc dùng tiền nhập hàng trong kỳ để tính lãi thực tế của đơn bán.

## Xuất báo cáo Excel

Chọn **Ngày**, **Tháng**, **Năm** hoặc **Khoảng ngày**. Bấm **Xem kỳ** ở Nhập hàng hoặc **Xem báo cáo** ở Doanh thu, rồi bấm **Xuất Excel**. Tệp .xlsx gồm toàn bộ kỳ đang xem, kể cả khi tìm kiếm trong bảng hoặc đang mở một mốc chi tiết.

| Trang tính | Nội dung |
| --- | --- |
| Tổng quan | Doanh thu thuần, số đã bán, tổng vốn và lãi dự kiến |
| Nhập hàng | Từng phiếu, mã hàng, size, đơn giá, thuế, số lượng, lãi và tổng tiền |
| Doanh thu | Tiền mặt, chuyển khoản, tiền đã hoàn, thuần, số lượng và khoản chờ xác nhận theo thời gian |
| Sản phẩm bán | Sản phẩm, size, số lượng giao, giá trị phân bổ trước hoàn và bình quân |
| Giao dịch | Mã đơn, thời điểm, hình thức thu hoặc hoàn, trạng thái và tiền tính vào doanh thu |

Báo cáo bán hàng dùng ngày đặt của đơn hoàn tất và ngày hoàn thực tế của giao dịch đã ghi nhận. Doanh thu thuần bằng tiền mặt và chuyển khoản đã xác nhận trừ tiền hoàn. Bộ lọc theo ngày mặc định chia theo giờ, theo tháng chia theo ngày, theo năm chia theo tháng. File Excel là bản chụp tại lúc tải, chỉnh file không thay đổi dữ liệu cửa hàng.

## Cài trên Codespaces

Dùng cho ứng dụng đã giải nén trong `/workspaces/mens-store/mens-store` chạy Spring Boot 3.x, Java 21, MySQL và Docker Compose với hai dịch vụ `web`, `db`. Bản tham chiếu đã có thanh toán Vietcombank và các tệp nghiệp vụ của cửa hàng. Đây là gói cập nhật áp dụng lên ứng dụng hiện có.

Mở Terminal của Codespaces rồi chạy nguyên khối sau.

```bash
cd /workspaces/mens-store &&
git fetch origin main &&
git show FETCH_HEAD:mens-store-v13/run.sh | bash
```

Trên V14, chờ **V13.11 OK**, mở cổng **8080** rồi tải lại bằng **Ctrl + F5**. Đăng nhập bằng tài khoản khách. Kiểm tra trang chủ, menu ảnh đại diện, đơn hàng và giỏ hàng. Nếu bộ cài dừng trước khi thay đổi, xem thông báo về phiên bản hoặc tệp cấu hình. Không xóa volume MySQL.

- Có thể cài sau V13.2, V13.3, V13.4, V13.5, V13.6, V13.7, V13.7.1, V13.8 hoặc trên V14. Nếu lần cài V13.7 dừng tại `finder.py`, chạy lại ba lệnh trên. Không cần chuyển nhánh hay đặt lại mã nguồn.
- Nếu đã cài V13 hoặc V13.1, bộ cài tìm bản sao lưu trong `$HOME/mens-store-v13-*` và so sánh nội dung từng tệp. Nó khôi phục các trang và tài nguyên gốc, bao gồm ShopController. Tệp do V13 tạo riêng cho cửa hàng chỉ được gỡ khi nội dung còn nguyên và có trong danh sách đã tạo. Thiếu bản sao lưu hoặc phát hiện xung đột thì dừng trước khi ghi. Không dùng bản ZIP mặc định để thay cửa hàng đã được tùy chỉnh.
- Những mẫu giao diện và ảnh V13 trước đây còn trong thư mục Git để đối chiếu khi khôi phục. Không sao chép nguyên thư mục này vào ứng dụng. V13.4 thêm CSS và JavaScript riêng cho trang chủ và đăng nhập. V13.7 thêm tìm kiếm trên trang chủ và trang danh sách sản phẩm. Các trang mua sắm khác giữ giao diện gốc.
- Bộ cài lấy đúng thư mục V13 từ Git, kiểm tra cấu hình Vietcombank hiện tại và sao lưu các tệp nguồn sắp sửa trong thư mục `$HOME/mens-store-1311-*`. Nó giữ nguyên tệp `.env`, cấu hình Compose, tài khoản nhận tiền và cách tạo VietQR đang dùng.
- Nếu cần, bộ cài khởi động dịch vụ cơ sở dữ liệu. Nó build và tạo lại dịch vụ web. Web có thể gián đoạn ngắn và người dùng có thể cần đăng nhập lại. Nếu build hay kiểm tra web lỗi, bộ cài khôi phục mã nguồn và thử phục hồi image web trước đó.
- Khi khởi động, ứng dụng tạo thêm các bảng `ms_contact`, `ms_admin_grant`, `ms_order_refunds`, `ms_purchases`, `ms_purchase_items` và `ms_return_items` nếu chưa có. Bản sao nguồn không chứa bản sao MySQL. Các bảng trên có thể còn lại sau khi khôi phục nguồn. Cài đặt không tự tạo phiếu hay thay đổi số lượng tồn.
- Thông báo **V13.11 OK** trên V14 xác nhận cấu hình nhận tiền, kiểm tra lớp đăng nhập, bộ điều khiển và giao diện Doanh thu trong tệp JAR của container, kiểm tra tài nguyên mới qua HTTP và yêu cầu đăng nhập khi mở báo cáo bằng phiên khách. Đăng nhập Admin để kiểm tra số liệu thật. Nếu web không khởi động, từ thư mục ứng dụng chạy `docker compose logs --tail=80 web`. Che thông tin cá nhân và thông tin đăng nhập trước khi chia sẻ log.

## Đọc báo cáo

| Muốn xem | Thao tác | Mức chi tiết mặc định |
| --- | --- | --- |
| Một ngày | Chọn **Ngày**, chọn ngày, bấm **Xem báo cáo** | 24 giờ, kể cả giờ không bán được hàng |
| Một tháng | Chọn **Tháng** và tháng cần xem | Từng ngày của tháng, gồm cả ngày 29/02 nếu có |
| Một năm | Chọn **Năm**, nhập năm | 12 tháng |
| Từ ngày này đến ngày khác | Chọn **Khoảng ngày**, nhập ngày đầu và ngày cuối | Tự động hoặc chọn từng ngày, tháng, năm |

Ví dụ, để đối chiếu từ 15/11/2026 đến 18/12/2026, chọn **Khoảng ngày** và **Chi tiết theo → Từng tháng**. Dòng tháng 11 chỉ tính từ 15/11, dòng tháng 12 chỉ tính đến hết 18/12. Chọn ngày bắt đầu sau ngày kết thúc sẽ báo lỗi.

1. Chuyển giữa **Doanh thu** và **Số lượng** trên biểu đồ. Bảng bên cạnh luôn có cả hai chỉ số.
2. Bấm cột biểu đồ hoặc mốc thời gian trong bảng để lọc **Sản phẩm đã bán**. Hai thẻ trên cùng vẫn là tổng cả kỳ. Tiêu đề và dòng tổng dưới bảng sản phẩm cho biết phạm vi đang xem.
3. Bấm tên sản phẩm để xem từng size, số lượng và giá trị đơn trước hoàn. Có thể sắp xếp theo doanh thu, số lượng hoặc tên. **Xem cả kỳ** để bỏ lựa chọn.
4. **Xuất CSV** tải toàn kỳ. **CSV chi tiết** giữ bảng tổng theo thời gian và giới hạn phần sản phẩm vào mốc đã chọn. Cả hai tệp đều dùng UTF-8, có dòng tổng và không có thông tin khách hàng.

### Ghi nhận tiền đã hoàn

1. Mở **Admin → Đổi trả & đánh giá**, kiểm tra yêu cầu và chọn **Chấp nhận trả hàng**. Sau khi thực nhận hàng trả, chọn **Xác nhận đã nhận hàng trả** rồi bấm **Cập nhật**.
2. Hoàn trả tiền cho khách và đối chiếu giao dịch bên ngoài hệ thống. Trong dòng yêu cầu đã xử lý, chọn **Ghi nhận hoàn tiền**. Hệ thống chỉ cho ghi nhận với đơn hoàn tất, đã xác nhận thanh toán và yêu cầu trả hàng đã xử lý xong.
3. Nhập số tiền thực trả theo đồng, hình thức hoàn và ngày giờ Việt Nam. Kiểm tra lại, đánh dấu xác nhận rồi bấm **Lưu khoản đã hoàn**. Mỗi đơn chỉ lưu một lần, cho phép hoàn một phần hoặc toàn bộ, tối đa bằng tiền đã thu. Nếu hoàn nhiều đợt, đối chiếu xong mới ghi tổng một lần. Không tự chuyển tiền, cộng tồn hoặc sửa thanh toán cũ.
4. Mở **Doanh thu → Trả hàng** và chọn kỳ có ngày hoàn. Đơn trả cũ đã xử lý chỉ được tính khi có bản ghi tiền thực hoàn. Đơn hủy, yêu cầu đang xét, bị từ chối hoặc chỉ mới chấp nhận không tạo khoản giảm.

### Doanh thu theo khách hàng

- Trong **Quản trị → Doanh thu**, chọn ngày, tháng, năm hoặc khoảng ngày rồi nhấn **Xem báo cáo**. Bảng duy nhất tại **Theo khách hàng** mặc định hiển thị mọi đơn trong kỳ, gồm cả khách vãng lai. Mỗi đơn một dòng. Bấm mã đơn để xem chi tiết.
- Chọn **Tất cả**, **Tiền mặt**, **Chuyển khoản** hoặc **Trả hàng**. Cột sản phẩm trả hiển thị tên, size, số lượng và trạng thái xử lý. Bộ lọc **Trả hàng** chỉ liệt kê khoản đã thực hoàn trong kỳ. Cột ngày giao lấy mốc hoàn tất từ lịch sử vận chuyển.
- Mặc định tính tiền bán theo ngày đặt của đơn hoàn tất. Có thể chuyển sang **Ngày giao** hoặc **Ngày thu**. Ngày thu tính cả đơn đã thanh toán chưa giao và loại đơn hủy. Ngày hoàn luôn tính theo thời điểm hoàn thực tế. Nếu đơn bán thuộc kỳ trước, chỉ khoản hoàn được trừ trong kỳ này.
- Mục **Xem đơn bán** giữ bộ lọc sản phẩm và đánh dấu dòng hàng tương ứng. Số tiền là của cả đơn. Báo cáo CSV và Excel tổng hợp giữ nguyên phạm vi cũ.

### Quy tắc tính

**Doanh thu thuần = Tiền mặt đã thu + Chuyển khoản đã xác nhận − Tiền đã hoàn cho khách.** Tổng quan, báo cáo theo kỳ, biểu đồ và CSV áp dụng cùng công thức. Thẻ Tổng quan tính lũy kế. Doanh thu dùng kỳ đang chọn. Khoản hoàn tính theo ngày hoàn thực tế, kể cả khi ngày đặt đơn nằm ngoài kỳ. Kỳ chỉ có khoản hoàn có thể có doanh thu âm.

Bảng sản phẩm dùng giá trị đơn hoàn tất trước hoàn và giữ số lượng đã bán. Bảng khách hàng liệt kê đúng số lượng yêu cầu trả theo size. Tiền hoàn nhập cho cả đơn nên báo cáo không tự chia khoản này cho từng món. Bấm tên sản phẩm để xem giá trị phân bổ, bấm **Xem đơn bán** để đối chiếu toàn đơn.

- Phần tiền thu chỉ tính đơn có trạng thái `HOAN_TAT` và `DA_THANH_TOAN`, bao gồm đơn vãng lai. Dùng **ngày đặt hàng** theo giờ Việt Nam, từ đầu ngày đầu đến trước 00 giờ ngày kế tiếp sau ngày cuối. Đơn đặt tháng 11 nhưng hoàn tất tháng 12 sẽ cập nhật doanh thu tháng 11.
- Mỗi đơn chỉ cộng `don_hang.tong_tien` một lần. Đây là số tiền cuối đơn đã trừ điểm sử dụng, gồm phí vận chuyển nếu có. Đây không phải lợi nhuận hay sao kê ngân hàng. Hoàn tiền xử lý bên ngoài cần đối chiếu riêng.
- Số lượng là tổng `chi_tiet_don_hang.so_luong`. Ví dụ 2 áo M và 1 áo XL của cùng một mẫu được tính là 3 sản phẩm. Đơn nhiều dòng được phân bổ số tiền theo tỷ trọng thành tiền, làm tròn lũy kế để tổng các dòng khớp đến từng đồng. Đơn cũ thiếu chi tiết vẫn có tiền, ghi số lượng 0 và hiện cảnh báo. Dòng chưa lưu size hiển thị **Theo mẫu**.
- Khoảng hỗ trợ từ năm 2000 đến 2100. Khoảng trên 3.661 ngày cần nhóm theo tháng hoặc năm. Chọn nhanh hôm nay, hôm qua, 7 ngày, 30 ngày, tháng này, tháng trước hoặc năm nay.

### Quản lý khách hàng

Vào **Khách hàng** tại `/quan-tri/tai-khoan`. Chọn tháng để xem đăng ký mới và sinh nhật. Bấm **Doanh thu theo khách hàng trong tháng** để xem tất cả đơn có doanh thu hoặc phát sinh hoàn tiền trong tháng đó. Hai chỉ số đã đăng ký và đang hoạt động là tổng hiện tại. Tìm hồ sơ bằng tên, email hoặc điện thoại. Mở rộng một hồ sơ để xem địa chỉ và ngày sinh. Chỉ tài khoản quản trị gốc được cấp hoặc thu hồi quyền quản trị. Thay đổi vai trò làm phiên cũ mất hiệu lực.

## Đối chiếu yêu cầu cuối kỳ

Các bổ sung phía khách của V13 như phân trang mới, sản phẩm liên quan, biểu mẫu liên hệ, cài đặt hồ sơ và trang lỗi tùy chỉnh không được cài lại. Mức đáp ứng các mục này phụ thuộc vào bản cửa hàng gốc. Các mục dưới đây đối chiếu với phần II, III và IV của `YeuCauCuoiKY.docx`. Đường dẫn lớp Java tính từ package `com.example.mens_store` sau khi cài.

| Nhóm yêu cầu | Vị trí và cách kiểm tra |
| --- | --- |
| Trang khách | Giữ ảnh, mẫu dùng chung và tính năng của cửa hàng. Trang chủ và đăng nhập có CSS riêng. |
| Danh sách và chi tiết | Tìm theo tên, mã, danh mục và mô tả. Có gợi ý nhanh, lọc danh mục và sắp xếp. Tìm theo giá và phân trang mới dùng riêng ở Admin. |
| Giỏ, đặt hàng và lịch sử | Giỏ hiện có dùng phiên hoặc tài khoản. Thêm, sửa, xóa và tính tổng. `OrderService` lưu đơn và chi tiết trong giao dịch, trạng thái đầu `CHO_XAC_NHAN`. Kiểm tra đặt hàng, lịch sử và trạng thái sau khi Admin xử lý. |
| Tài khoản và quyền | Hồ sơ chỉ mở khi khách chọn xem thông tin. SecurityConfig, CustomerPrincipal và MemberSettings hỗ trợ quản trị viên cấp hoặc thu hồi quyền. |
| Liên hệ và phản hồi | Quản trị viên có thể xem, xử lý và ẩn liên hệ đã lưu. Không thêm biểu mẫu liên hệ mới của V13 vào trang khách. |
| Giao diện Admin và thống kê | `admin/studio-nav.html` chứa thanh bên và thanh trên. Tổng quan giữ bốn thẻ gồm sản phẩm, đơn, tài khoản và doanh thu theo đề bài. `SalesJpaRepository` dùng COUNT, SUM, GROUP BY, Chart.js hiển thị 6 tháng đã kết thúc. Số tài khoản là liên kết tới quản lý khách hàng. |
| Danh mục, sản phẩm và kho | `AdminCategoryController`, `AdminController`. Tạo, sửa, tìm, lọc, phân trang, kiểm tra dữ liệu, tải ảnh MultipartFile, xác nhận trước khi ẩn hoặc xóa. Chỉ xóa danh mục trống. Sản phẩm ngừng kinh doanh dùng xóa mềm. Giữ quy trình tồn theo size trên bản đã cài tính năng này. |
| Đơn hàng và báo cáo | Xem chi tiết, xác nhận, giao hàng, hoàn tất hoặc hủy theo trạng thái. `RevenueController` → `RevenueService` → `RevenueRepository` → MySQL → `admin/revenue.html`. Báo cáo đọc tổng đơn và dòng hàng trong một truy vấn, dùng khoảng ngày và nhóm theo kỳ. |
| Phân tích thống kê và AI | `BusinessInsights.predict` dùng hồi quy tuyến tính chạy tại máy trên tối đa 6 tháng đã kết thúc. Cần ít nhất 3 tháng có đơn hoàn tất. Đây là ước tính cho tháng hiện tại. Mục **Báo cáo AI** sử dụng tích hợp sẵn của dự án và cần cấu hình `AI_API_KEY` hợp lệ để tạo báo cáo trực tuyến. |
| Spring Boot, MVC và cấu trúc | Bản tham chiếu chạy Spring Boot 3.4.5, Java 21 và Maven. Constructor injection, application.properties, hơn 12 trang Thymeleaf. Các package controller, service, repository, entity, dto, config, exception. |
| JPA và Hibernate | 7 entity gồm CatalogGroup, CatalogItem, PurchaseRecord, PurchaseLine, MemberRecord, StaffGrant và Inquiry. Quan hệ sản phẩm – danh mục, đơn – dòng hàng với cascade persist và orphanRemoval, StaffGrant – MemberRecord một-một. Dùng query method, JPQL và native query. JDBC tiếp tục phục vụ các nghiệp vụ có sẵn. |
| REST và ngoại lệ | `ItemApiController`, `ItemInput`, dữ liệu trả về qua Product và ResponseEntity, `ItemApiErrors` xử lý lỗi bằng RestControllerAdvice. `StudioAdvice` bổ sung dữ liệu chung cho giao diện. |
| Mẫu thiết kế | MVC ở RevenueController, RevenueService và revenue.html. Repository ở ItemJpaRepository và RevenueRepository. DTO ở ItemInput, ContactInput, ProfileInput và SalesWindow. |
| Dữ liệu | Dùng sản phẩm và đơn có sẵn. Không tự nạp dữ liệu minh họa. |

## Kiểm thử và trình bày

**Postman**. Trên môi trường thử, nhập [mens-store.postman_collection.json](mens-store.postman_collection.json). Đặt `baseUrl` theo máy đang chạy, mặc định `http://localhost:8080`. Đặt `adminLogin` và `adminPassword` trong biến cục bộ. Chạy đủ thứ tự để lấy cookie và CSRF. Bộ thử tạo một mẫu, kiểm tra và ẩn mẫu này sau khi chạy. Không đưa mật khẩu vào tệp chia sẻ.

| Phương thức | Đường dẫn | Mục đích |
| --- | --- | --- |
| GET | `/api/v1/products` | Danh sách phân trang |
| GET | `/api/v1/products/{id}` | Chi tiết |
| POST | `/api/v1/products` | Tạo mẫu |
| PUT | `/api/v1/products/{id}` | Cập nhật |
| DELETE | `/api/v1/products/{id}` | Ngừng kinh doanh |

### Kiểm tra bộ cài

Khi có thư mục gói cập nhật tại máy, dùng `python3 install.py /duong/dan/ung-dung --check` để xem số tệp cần đổi và `python3 test_update.py /duong/dan/ung-dung` để thử cài hai lần, kiểm tra khôi phục trên bản sao. Tùy chọn `--apply` chỉ sửa nguồn. Tùy chọn `--deploy` kiểm tra cấu hình và chạy Compose. Sau khi áp dụng, chạy `./mvnw test` từ thư mục ứng dụng.

Đã kiểm thử V13.9 khi nâng cấp từ V13.8 trên mã cuối kỳ V14. Maven với Java 21 đạt 45 kiểm thử. Trình duyệt Chromium và cơ sở dữ liệu MariaDB thử nghiệm đã kiểm tra thay đổi thông tin liên hệ với SMTP nội bộ, yêu cầu trả một phần, hạn 3 ngày, ghi nhận tiền hoàn khác ngày bán, phân quyền xem hóa đơn và tải PDF một hoặc nhiều trang.

Đã chạy bản V13.8 trên mã V14 với Java 21 và MariaDB thử nghiệm. Cả 37 kiểm thử Maven đã đạt. Đã kiểm tra bằng Chromium việc đăng ký, đăng nhập từ hai giao diện, chuyển về trang chủ, mở hồ sơ, xem đơn, xem điểm, mở giỏ hàng, đăng xuất và đăng nhập quản trị. Đã thử các chiều rộng từ 320 đến 1.440 pixel. Chưa triển khai trực tiếp vào Codespaces.

Đã kiểm thử V13.7.1 trên mã nguồn nhánh `cuoi-ky-v14` tại `87dc3f5`. Maven với Java 21 chạy đạt 37 kiểm thử. Đã chạy ứng dụng với MariaDB thử nghiệm và kiểm tra trên Chromium các trường hợp tìm có dấu, không dấu, theo mã, lọc giá, chuyển trang, xem chi tiết và gửi biểu mẫu khi tắt JavaScript. Bộ cài được kiểm tra trên bản sao, bao gồm cài lại và khôi phục khi giả lập lỗi triển khai. Chưa xác minh trực tiếp Docker trong Codespaces.

Bản V13.6 đã vượt qua 25 kiểm thử Java trên bản thử đăng nhập bằng email. Đã thử các phiếu nhiều size, trùng hóa đơn, giao dịch bị hủy khi sai size, tải Excel theo ngày, tháng, năm, khoảng ngày và kỳ trống. Đã kiểm tra hoàn toàn bộ, hoàn một phần, ngăn trùng lặp và trường hợp ngày chỉ có hoàn tiền. Đã đối chiếu tiền mặt và chuyển khoản theo cả ba mốc ngày, kiểm tra phân trang, đơn nhiều size, đơn thiếu thời điểm giao và khoản chưa xác nhận. Đã so sánh nội dung các tệp khách hàng sau khi cài trực tiếp và sau khi khôi phục từ V13.1. Đã kiểm tra đặt hàng vãng lai, QR thử, trang quản trị, quyền xem báo cáo, CSV và giao diện trên Chromium. Môi trường thử dùng MariaDB, mô phỏng thao tác Docker khi kiểm tra bộ cài. Chưa triển khai trực tiếp lên Codespaces hoặc chuyển tiền thật.

### Gợi ý demo 6 phút

1. **Phút 0–2**. Đăng ký, tìm sản phẩm, chọn size, cập nhật giỏ, đặt COD và xem lịch sử.
2. **Phút 2–4**. Đăng nhập Admin ở cửa sổ khác, tạo và chỉnh một mẫu, ẩn mẫu, xử lý đơn thử rồi tải lại lịch sử bên khách.
3. **Phút 4–5**. Chọn khoảng ngày chứa đơn, bấm cột biểu đồ, mở size, xem đơn bán, hai hình thức thu tiền và tiền trả hàng. Vào Khách hàng để xem thống kê riêng. Giải thích nguồn dữ liệu của dự báo.
4. **Phút 5–6**. Chạy bộ Postman. Mở lớp xử lý doanh thu và giải thích vì sao đơn nhiều dòng chỉ được cộng tiền một lần.

Khi vấn đáp, thử tự đổi số sản phẩm mỗi trang trong `CollectionService.browse` và chạy lại kiểm thử. Chuẩn bị giải thích giao dịch, BCrypt, quyền quản trị, phân trang, xóa mềm và sự khác nhau giữa ngày đặt với ngày hoàn tất.


V13.10 đã được thử trên bản V14 với Java 21 và 49 kiểm thử Maven. Kiểm tra Chromium với dữ liệu thử gồm đăng nhập quản trị, giới hạn 0, 9, 10, dự báo, lưu trực tiếp, phân bổ lần đầu, lịch sử và từ chối dữ liệu cũ khi hai size thay đổi nhưng tổng không đổi.
