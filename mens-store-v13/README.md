# mens-store V13.1 · Doanh thu, khách hàng và cửa hàng

V13 bổ sung trang **Doanh thu** riêng trong Admin. Trang này chỉ có hai chỉ số, tiền bán hàng và số sản phẩm bán ra. Thống kê người mua nằm trong **Khách hàng**. Các số liệu trên trang lấy từ cơ sở dữ liệu của cửa hàng.

## Bản sửa đăng nhập email

Nếu lần cài V13 trước dừng ở `EmailLoginTest.java` với lỗi `userDetailsService` cần 5 tham số nhưng chỉ nhận 4, chạy lại khối lệnh dưới đây. V13.1 giữ hàm đăng nhập 4 tham số và chuyển việc cấp `StaffRepository` sang hàm khởi tạo của `SecurityConfig`. Bản sửa không ghi đè `EmailLoginTest.java`, không tắt biên dịch kiểm thử và giữ nguyên trạng thái tài khoản. Khi chạy trên nguồn đã cài đủ V13, phần sửa Java chỉ cập nhật cấu hình đăng nhập.

## Cài trên Codespaces

Dùng cho ứng dụng đã giải nén trong `/workspaces/mens-store/mens-store` chạy Spring Boot 3.x, Java 21, MySQL và Docker Compose với hai dịch vụ `web`, `db`. Bản tham chiếu đã có thanh toán Vietcombank và các tệp nghiệp vụ của cửa hàng. Đây là gói cập nhật áp dụng lên ứng dụng hiện có.

Mở Terminal của Codespaces rồi chạy nguyên khối sau.

```bash
cd /workspaces/mens-store &&
git fetch origin main &&
git show FETCH_HEAD:mens-store-v13/run.sh | bash
```

Chờ **V13.1 OK**, mở cổng **8080** rồi tải lại bằng **Ctrl + F5**. Vào `/dang-nhap` bằng tài khoản quản trị. Mở **Doanh thu** hoặc truy cập `/quan-tri/doanh-thu`. Nếu bộ cài dừng trước khi thay đổi, xem thông báo về phiên bản hoặc tệp cấu hình. Không xóa volume MySQL.

- Bộ cài lấy đúng thư mục V13 từ Git, kiểm tra cấu hình Vietcombank hiện tại và sao lưu các tệp nguồn sắp sửa trong thư mục riêng dưới `$HOME`. Nó giữ nguyên tệp `.env`, cấu hình Compose, tài khoản nhận tiền và cách tạo VietQR đang dùng.
- Nếu cần, bộ cài khởi động dịch vụ cơ sở dữ liệu. Nó build và tạo lại dịch vụ web. Web có thể gián đoạn ngắn và người dùng có thể cần đăng nhập lại. Nếu build hay kiểm tra web lỗi, bộ cài khôi phục mã nguồn và thử phục hồi image web trước đó.
- Khi khởi động, ứng dụng tạo thêm bảng `ms_contact` và `ms_admin_grant` nếu chưa có. Bản sao nguồn không chứa bản sao MySQL. Hai bảng trên có thể còn lại sau khi khôi phục nguồn. Chỉ thêm 20 sản phẩm mẫu khi cả bảng danh mục lẫn bảng sản phẩm đều rỗng. Sản phẩm khởi tạo có tồn kho bằng 0, cần nhập tồn thật theo size trước khi bán.
- Thông báo **V13.1 OK** xác nhận cấu hình nhận tiền, kiểm tra lớp đăng nhập, bộ điều khiển và giao diện Doanh thu trong tệp JAR của container, kiểm tra tài nguyên mới qua HTTP và yêu cầu đăng nhập khi mở báo cáo bằng phiên khách. Đăng nhập Admin để kiểm tra số liệu thật. Nếu web không khởi động, từ thư mục ứng dụng chạy `docker compose logs --tail=80 web`. Che thông tin cá nhân và thông tin đăng nhập trước khi chia sẻ log.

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
3. Bấm tên sản phẩm để xem từng size, số lượng và doanh thu tương ứng. Có thể sắp xếp theo doanh thu, số lượng hoặc tên. **Xem cả kỳ** để bỏ lựa chọn.
4. **Xuất CSV** tải toàn kỳ. **CSV chi tiết** giữ bảng tổng theo thời gian và giới hạn phần sản phẩm vào mốc đã chọn. Cả hai tệp đều dùng UTF-8, có dòng tổng và không có thông tin khách hàng.

### Quy tắc tính

- Giữ quy tắc hiện hành của cửa hàng. Chỉ tính đơn có trạng thái `HOAN_TAT`, bao gồm đơn vãng lai. Dùng **ngày đặt hàng** theo giờ Việt Nam, từ đầu ngày đầu đến trước 00 giờ ngày kế tiếp sau ngày cuối. Đơn đặt tháng 11 nhưng hoàn tất tháng 12 sẽ cập nhật doanh thu tháng 11.
- Mỗi đơn chỉ cộng `don_hang.tong_tien` một lần. Đây là số tiền cuối đơn đã trừ điểm sử dụng, gồm phí vận chuyển nếu có. Đây không phải lợi nhuận hay sao kê ngân hàng. Hoàn tiền xử lý bên ngoài cần đối chiếu riêng.
- Số lượng là tổng `chi_tiet_don_hang.so_luong`. Ví dụ 2 áo M và 1 áo XL của cùng một mẫu được tính là 3 sản phẩm. Đơn nhiều dòng được phân bổ số tiền theo tỷ trọng thành tiền, làm tròn lũy kế để tổng các dòng khớp đến từng đồng. Đơn cũ thiếu chi tiết vẫn có tiền, ghi số lượng 0 và hiện cảnh báo. Dòng chưa lưu size hiển thị **Theo mẫu**.
- Khoảng hỗ trợ từ năm 2000 đến 2100. Khoảng trên 3.661 ngày cần nhóm theo tháng hoặc năm. Chọn nhanh hôm nay, hôm qua, 7 ngày, 30 ngày, tháng này, tháng trước hoặc năm nay.

### Quản lý khách hàng

Vào **Khách hàng** tại `/quan-tri/tai-khoan`. Chọn tháng để xem đăng ký mới, sinh nhật và 10 khách có tổng giá trị tiền hàng cao nhất trước giảm giá. Bảng xếp hạng chỉ tính đơn hoàn tất gắn tài khoản. Hai chỉ số đã đăng ký và đang hoạt động là tổng hiện tại. Tìm hồ sơ bằng tên, email hoặc điện thoại. Mở rộng một hồ sơ để xem địa chỉ và ngày sinh. Chỉ tài khoản quản trị gốc được cấp hoặc thu hồi quyền quản trị. Thay đổi vai trò làm phiên cũ mất hiệu lực.

## Đối chiếu yêu cầu cuối kỳ

Các mục dưới đây đối chiếu với phần II, III và IV của `YeuCauCuoiKY.docx`. Đường dẫn lớp Java tính từ package `com.example.mens_store` sau khi cài.

| Nhóm yêu cầu | Vị trí và cách kiểm tra |
| --- | --- |
| Trang chủ, bố cục, giao diện di động | `home.mens.html`, `studio.html`, `fragments.html`, Bootstrap và CSS dùng chung. Banner, danh mục, hàng nổi bật, tìm kiếm và đăng nhập. Ảnh minh họa mới áp dụng cho ảnh mẫu mặc định, giữ các ảnh cửa hàng tự tải. |
| Danh sách và chi tiết | `ShopController`, `CollectionService`, `ItemJpaRepository`. Từ khóa, danh mục, khoảng giá, sắp xếp, 12 mẫu mỗi trang qua Pageable và Sort. `/san-pham/{id}` dùng PathVariable, hiển thị tối đa 4 mẫu liên quan. |
| Giỏ, đặt hàng và lịch sử | Giỏ hiện có dùng phiên hoặc tài khoản. Thêm, sửa, xóa và tính tổng. `OrderService` lưu đơn và chi tiết trong giao dịch, trạng thái đầu `CHO_XAC_NHAN`. Kiểm tra đặt hàng, lịch sử và trạng thái sau khi Admin xử lý. |
| Tài khoản, xác thực và quyền | `SecurityConfig`, `CustomerPrincipal`, `MemberSettings`, `CustomerSessionFilter`. Spring Security, BCrypt, USER, CUSTOMER và ADMIN. Hồ sơ, đổi mật khẩu, khóa và mở khóa. Bảo vệ `/admin/**`, `/quan-tri/**` và `/api/v1/**`. |
| Liên hệ và phản hồi | `ContactInput`, `ContactController`, `InquiryRepository`. Thử email sai để xem lỗi trên form, sau đó gửi hợp lệ. Vào **Liên hệ** để xử lý hoặc ẩn. Mục **Bình luận** quản lý phản hồi sản phẩm. Có flash message và trang 403, 404. |
| Giao diện Admin và thống kê | `admin/studio-nav.html` chứa thanh bên và thanh trên. Tổng quan giữ bốn thẻ gồm sản phẩm, đơn, tài khoản và doanh thu theo đề bài. `SalesJpaRepository` dùng COUNT, SUM, GROUP BY, Chart.js hiển thị 6 tháng đã kết thúc. Số tài khoản là liên kết tới quản lý khách hàng. |
| Danh mục, sản phẩm và kho | `AdminCategoryController`, `AdminController`. Tạo, sửa, tìm, lọc, phân trang, kiểm tra dữ liệu, tải ảnh MultipartFile, xác nhận trước khi ẩn hoặc xóa. Chỉ xóa danh mục trống. Sản phẩm ngừng kinh doanh dùng xóa mềm. Giữ quy trình tồn theo size trên bản đã cài tính năng này. |
| Đơn hàng và báo cáo | Xem chi tiết, xác nhận, giao hàng, hoàn tất hoặc hủy theo trạng thái. `RevenueController` → `RevenueService` → `RevenueRepository` → MySQL → `admin/revenue.html`. Báo cáo đọc tổng đơn và dòng hàng trong một truy vấn, dùng khoảng ngày và nhóm theo kỳ. |
| Phân tích thống kê và AI | `BusinessInsights.predict` dùng hồi quy tuyến tính chạy tại máy trên tối đa 6 tháng đã kết thúc. Cần ít nhất 3 tháng có đơn hoàn tất. Đây là ước tính cho tháng hiện tại. Mục **Báo cáo AI** sử dụng tích hợp sẵn của dự án và cần cấu hình `AI_API_KEY` hợp lệ để tạo báo cáo trực tuyến. |
| Spring Boot, MVC và cấu trúc | Bản tham chiếu chạy Spring Boot 3.4.5, Java 21 và Maven. Constructor injection, application.properties, hơn 12 trang Thymeleaf. Các package controller, service, repository, entity, dto, config, exception. |
| JPA và Hibernate | 7 entity gồm CatalogGroup, CatalogItem, PurchaseRecord, PurchaseLine, MemberRecord, StaffGrant và Inquiry. Quan hệ sản phẩm – danh mục, đơn – dòng hàng với cascade persist và orphanRemoval, StaffGrant – MemberRecord một-một. Dùng query method, JPQL và native query. JDBC tiếp tục phục vụ các nghiệp vụ có sẵn. |
| REST và ngoại lệ | `ItemApiController`, `ItemInput`, dữ liệu trả về qua Product và ResponseEntity, `ItemApiErrors` xử lý lỗi bằng RestControllerAdvice. `StudioAdvice` bổ sung dữ liệu chung cho giao diện. |
| Mẫu thiết kế | MVC ở RevenueController, RevenueService và revenue.html. Repository ở ItemJpaRepository và RevenueRepository. DTO ở ItemInput, ContactInput, ProfileInput và SalesWindow. |
| Dữ liệu mẫu và lịch sử | `StudioSchema` dùng CommandLineRunner. Có thể xem quá trình cập nhật theo từng phiên bản trong lịch sử Git. Không có căn cứ xác minh công cụ tạo dự án ban đầu bằng Spring Initializr chỉ từ bản mã đã giải nén. |

## Kiểm thử và trình bày

**Postman**. Trên môi trường thử, nhập [mens-store.postman_collection.json](mens-store.postman_collection.json). Đặt `baseUrl` theo máy đang chạy, mặc định `http://localhost:8080`. Đặt `adminLogin` và `adminPassword` trong biến cục bộ. Chạy đủ thứ tự để lấy cookie và CSRF. Bộ thử tạo một mẫu, kiểm tra và ẩn mẫu này sau khi chạy. Không đưa mật khẩu vào tệp chia sẻ.

| Phương thức | Đường dẫn | Mục đích |
| --- | --- | --- |
| GET | `/api/v1/products` | Danh sách phân trang |
| GET | `/api/v1/products/{id}` | Chi tiết |
| POST | `/api/v1/products` | Tạo mẫu |
| PUT | `/api/v1/products/{id}` | Cập nhật |
| DELETE | `/api/v1/products/{id}` | Ngừng kinh doanh |

**Bộ cài**. Khi có thư mục gói cập nhật tại máy, dùng `python3 install.py /duong/dan/ung-dung --check` để xem số tệp cần đổi và `python3 test_update.py /duong/dan/ung-dung` để thử cài hai lần, kiểm tra khôi phục trên bản sao. Tùy chọn `--apply` chỉ sửa nguồn. Tùy chọn `--deploy` kiểm tra cấu hình và chạy Compose. Sau khi áp dụng, chạy `./mvnw test` từ thư mục ứng dụng.

**Kết quả trên môi trường thử**. V13.1 chạy đạt 15 kiểm thử Java trên bản thử có đăng nhập email, gồm 6 kiểm thử báo cáo, 8 kiểm thử đặt hàng và 1 kiểm thử tái hiện cách gọi 4 tham số của bản cũ. Đã kiểm tra quyền truy cập báo cáo trước, trong và sau khi cấp quyền quản trị trên máy thử. Bộ Postman chạy bằng Newman gồm 10 yêu cầu và 19 kiểm tra. Đã đối chiếu số liệu SQL, màn hình, CSV, mốc 00 giờ và 23 giờ 59 phút 59 giây, năm nhuận, khoảng qua năm, ngày trống, nhiều size, quyền truy cập và giao diện Chromium trên máy tính và điện thoại. Kiểm tra tích hợp dùng MariaDB tách biệt với dữ liệu giả lập. Chưa chạy trên MySQL của Codespaces, gọi AI trực tuyến hoặc chuyển tiền thật.

### Gợi ý demo 6 phút

1. **Phút 0–2**. Đăng ký, lọc theo giá, xem mẫu liên quan, chọn size, cập nhật giỏ, đặt COD và xem lịch sử.
2. **Phút 2–4**. Đăng nhập Admin ở cửa sổ khác, tạo và chỉnh một mẫu, ẩn mẫu, xử lý đơn thử rồi tải lại lịch sử bên khách.
3. **Phút 4–5**. Chọn khoảng ngày chứa đơn, bấm cột biểu đồ, mở size và so sánh CSV. Vào Khách hàng để xem thống kê riêng. Giải thích nguồn dữ liệu của dự báo.
4. **Phút 5–6**. Chạy bộ Postman. Mở lớp xử lý doanh thu và giải thích vì sao đơn nhiều dòng chỉ được cộng tiền một lần.

Khi vấn đáp, thử tự đổi số sản phẩm mỗi trang trong `CollectionService.browse` và chạy lại kiểm thử. Chuẩn bị giải thích giao dịch, BCrypt, quyền quản trị, phân trang, xóa mềm và sự khác nhau giữa ngày đặt với ngày hoàn tất.
