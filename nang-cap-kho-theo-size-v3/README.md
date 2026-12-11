# MENS STORE – Kho theo từng size (V3)

Bản V3 bổ sung phần **hiển thị số lượng thực tế riêng cho từng size ngay trên thẻ sản phẩm** trong Admin `/quan-tri/ton-kho-size`, biểu mẫu nhập tồn riêng cho S/M/L/XL/XXL, quần 28–36, bảng tổng và **30 lần điều chỉnh gần nhất** theo từng size. Giữ cơ chế trừ đúng size khi đặt hàng và hoàn đúng size khi hủy hợp lệ của bộ kho trước.

**Không tự chia tổng kho.** Nếu sản phẩm đang có tổng 31 chiếc, chỉ Admin kiểm kê mới có thể biết S/M/L/XL/XXL thực tế mỗi size còn bao nhiêu. Khi phân bổ lần đầu, tổng số lượng nhập vào phải bằng số tồn hiện có; sau đó hệ thống đồng bộ tổng = tổng size.

Hệ thống màu hiện áp dụng theo mẫu sản phẩm, không tự tạo biến thể màu × size.

## Kiểm tra Codespaces trước khi chỉnh

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:nang-cap-kho-theo-size-v3/mens-size-v3.zip > /tmp/mens-size-v3.zip
mkdir -p /tmp/mens-size-v3
unzip -oq /tmp/mens-size-v3.zip -d /tmp/mens-size-v3
python3 /tmp/mens-size-v3/install.py /workspaces/mens-store/mens-store --check
```

Nếu `--check` báo không tương thích, **dừng ngay, không ép cài**. Bản vá chỉ sửa tệp đã được nhận diện, có backup và chống chạy trùng.

Trước khi tiếp tục, kiểm tra `docker compose ps -a` và xác nhận **MySQL Up (healthy)**. Với lần cài mới, **sao lưu database có kiểm tra lệnh thành công** rồi tạo ba bảng bằng `/tmp/mens-size-v3/sql/upgrade_size_inventory.sql`. Nếu đã có bảng kho theo size, không chạy lại SQL. Không xóa volume Docker.

Sau khi database an toàn và đã sao lưu:

```bash
python3 /tmp/mens-size-v3/install.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
mvn -DskipTests compile
# Chỉ khi BUILD SUCCESS và db hoạt động:
docker compose build web && docker compose up -d --no-build web
```

Admin mở `/quan-tri/ton-kho-size/8`, nhập các lượng S/M/L/XL/XXL đúng số thực tế rồi lưu, kiểm tra API `/san-pham/8/ton-kho-thuc-te` (nếu đã có) hoặc `/api/san-pham/8/ton-kho-size`. Bản ZIP chứa README.md đầy đủ, SQL migration, SQL đối chiếu, mã nguồn mới, bộ cài, rollback và báo cáo kiểm thử.

Kiểm thử thực hiện: Java 21 `javac --release 21` với stub Spring/JDBC, logic đọc số lượng riêng từng size, lịch sử, Node syntax, Python compile, installer mới/V1/V2, chạy lặp, từ chối ghi đè file tùy biến, HTML/CSRF. **Chưa có quyền kiểm thử Maven/MySQL/website thật trong Codespaces**; không khẳng định đã được áp dụng lên website đang chạy.
