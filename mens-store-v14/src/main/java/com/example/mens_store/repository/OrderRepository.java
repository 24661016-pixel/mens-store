
package com.example.mens_store.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import com.example.mens_store.service.MensSizeInventory;
import com.example.mens_store.service.MensCommerce;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.example.mens_store.model.CheckoutForm;
import com.example.mens_store.model.OrderLine;
import com.example.mens_store.model.ShopOrder;

import java.sql.PreparedStatement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Repository
@org.springframework.context.annotation.DependsOn("sizeSchema")
public class OrderRepository {
    private final JdbcTemplate jdbc;
    private final MensSizeInventory sizeInventory;
    private final MensCommerce mensCommerce;

    public OrderRepository(JdbcTemplate jdbc, MensSizeInventory sizeInventory, MensCommerce mensCommerce) {
        this.jdbc = jdbc;
        this.sizeInventory = sizeInventory;
        this.mensCommerce = mensCommerce;
    }

    // Ánh xạ dữ liệu đơn hàng từ MySQL sang ShopOrder
    private static final RowMapper<ShopOrder> ORDER = (rs, n) -> {

        LocalDateTime paidAt = rs.getObject("thoi_gian_thanh_toan", LocalDateTime.class);

        return new ShopOrder(
            rs.getLong("don_hang_id"),
            rs.getString("ma_don_hang"),
            rs.getString("ten_nguoi_nhan"),
            rs.getString("sdt_nguoi_nhan"),
            rs.getString("dia_chi_giao_hang"),
            rs.getString("ghi_chu"),
            rs.getLong("tong_tien"),
            rs.getString("trang_thai"),
            rs.getObject("thoi_gian_dat", LocalDateTime.class),

            // Thông tin thanh toán
            rs.getString("phuong_thuc_thanh_toan"),
            rs.getString("trang_thai_thanh_toan"),
            paidAt,
            rs.getString("ma_giao_dich_ngan_hang")
        );
    };

    // Tạo bản ghi và lấy ID tự động
    private long generated(String keyColumn, String sql, Object... values) {

        KeyHolder holder = new GeneratedKeyHolder();

        jdbc.update(conn -> {

            PreparedStatement ps = conn.prepareStatement(
                sql,
                new String[] {keyColumn}
            );

            for (int i = 0; i < values.length; i++) {
                ps.setObject(i + 1, values[i]);
            }

            return ps;

        }, holder);

        return Objects.requireNonNull(holder.getKey()).longValue();
    }

    // Tạo thông tin khách hàng
    public long insertCustomer(CheckoutForm f) {

        return generated(
            "khach_hang_id",
            "INSERT INTO khach_hang(ho_ten,so_dien_thoai,email,dia_chi) VALUES(?,?,?,?)",
            f.getFullName().trim(),
            f.getPhone().trim(),
            f.getEmail(),
            f.getAddress().trim()
        );
    }

    // Tạo đơn hàng và lưu phương thức thanh toán
    public long insertOrder(
            long customerId,
            String code,
            CheckoutForm f,
            long total,
            String paymentMethod, Long accountId) {

        String paymentStatus;

        if ("COD".equals(paymentMethod)) {

            paymentStatus = "CHUA_THANH_TOAN";

        } else if ("CHUYEN_KHOAN".equals(paymentMethod)) {

            paymentStatus = "CHO_KIEM_TRA";

        } else {

            throw new IllegalArgumentException(
                "Phương thức thanh toán không hợp lệ"
            );
        }

        String sql =
            "INSERT INTO don_hang(" +
            "tai_khoan_id," +
            "ma_don_hang," +
            "khach_hang_id," +
            "ten_nguoi_nhan," +
            "sdt_nguoi_nhan," +
            "dia_chi_giao_hang," +
            "ghi_chu," +
            "tam_tinh," +
            "phi_giao_hang," +
            "tong_tien," +
            "phuong_thuc_thanh_toan," +
            "trang_thai," +
            "trang_thai_thanh_toan" +
            ") VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)";

        long newOrderId = generated(
            "don_hang_id",
            sql,
            accountId,
            code,
            customerId,
            f.getFullName().trim(),
            f.getPhone().trim(),
            f.getAddress().trim(),
            f.getNote(),
            total,
            0,
            total,
            paymentMethod,
            "CHO_XAC_NHAN",
            paymentStatus
        );
        mensCommerce.onOrderCreated(newOrderId, code, accountId, f.getRedeemPoints(), total);
        return newOrderId;
    }

    // Lưu từng sản phẩm trong đơn hàng
    public void insertLine(
            long orderId,
            int productId,
            String name,
            int qty,
            long price,
            long subtotal,
            String size) {

        jdbc.update(
            "INSERT INTO chi_tiet_don_hang(" +
            "don_hang_id,san_pham_id,ten_san_pham," +
            "so_luong,don_gia,thanh_tien,kich_co" +
            ") VALUES(?,?,?,?,?,?,?)",
            orderId,
            productId,
            name,
            qty,
            price,
            subtotal,
            size
        );
    
        // MENS_SIZE_STOCK_V1: trừ đúng size trong cùng transaction đặt hàng.
        sizeInventory.reserveForLine(orderId, productId, size, qty);
    }

    // Trừ số lượng tồn kho
    public boolean decrementStock(int productId, int amount) {

        return jdbc.update(
            "UPDATE san_pham " +
            "SET so_luong_ton=so_luong_ton-? " +
            "WHERE san_pham_id=? " +
            "AND so_luong_ton>=? " +
            "AND trang_thai=1 AND EXISTS (SELECT 1 FROM danh_muc d WHERE d.danh_muc_id=san_pham.danh_muc_id AND d.trang_thai=1)",
            amount,
            productId,
            amount
        ) == 1;
    }

    // Lấy danh sách đơn hàng
    public List<ShopOrder> all() {

        return jdbc.query(
            "SELECT * FROM don_hang ORDER BY don_hang_id DESC LIMIT 200",
            ORDER
        );
    }

    // Lấy thông tin một đơn hàng
    public ShopOrder get(long id) {

        return jdbc.query(
            "SELECT * FROM don_hang WHERE don_hang_id=?",
            ORDER,
            id
        ).stream()
            .findFirst()
            .orElseThrow(() ->
                new IllegalArgumentException(
                    "Không tìm thấy đơn hàng"
                )
            );
    }

    // Khóa đơn hàng khi cập nhật trạng thái
    public String lockStatus(long id) {

        return jdbc.query(
            "SELECT trang_thai FROM don_hang " +
            "WHERE don_hang_id=? FOR UPDATE",
            (rs, n) -> rs.getString(1),
            id
        ).stream()
            .findFirst()
            .orElseThrow(() ->
                new IllegalArgumentException(
                    "Không tìm thấy đơn hàng"
                )
            );
    }

    // Kiểm tra đơn chuyển khoản chưa được xác nhận thanh toán
    public boolean isTransferPaymentPending(long orderId) {

        Integer count = jdbc.queryForObject(
            "SELECT COUNT(*) FROM don_hang " +
            "WHERE don_hang_id=? " +
            "AND phuong_thuc_thanh_toan='CHUYEN_KHOAN' " +
            "AND trang_thai_thanh_toan <> 'DA_THANH_TOAN'",
            Integer.class,
            orderId
        );

        return count != null && count > 0;
    }

    // Admin xác nhận đã nhận tiền chuyển khoản
    public int confirmTransferPayment(
            long orderId,
            String transactionCode) {

        return jdbc.update(
            "UPDATE don_hang SET " +
            "trang_thai_thanh_toan='DA_THANH_TOAN', " +
            "thoi_gian_thanh_toan=NOW(), " +
            "ma_giao_dich_ngan_hang=? " +
            "WHERE don_hang_id=? " +
            "AND phuong_thuc_thanh_toan='CHUYEN_KHOAN' " +
            "AND trang_thai_thanh_toan IN ('CHO_KIEM_TRA','CHUA_THANH_TOAN') " +
            "AND trang_thai <> 'DA_HUY'",
            transactionCode,
            orderId
        );
    }

    // Lấy các sản phẩm thuộc đơn hàng
    public List<OrderLine> lines(long orderId) {

        return jdbc.query(
            "SELECT * FROM chi_tiet_don_hang WHERE don_hang_id=?",
            (rs, n) -> new OrderLine(
                rs.getInt("san_pham_id"),
                rs.getString("ten_san_pham"),
                rs.getInt("so_luong"),
                rs.getLong("don_gia"),
                rs.getLong("thanh_tien"),
                rs.getString("kich_co")
            ),
            orderId
        );
    }

    // Hoàn lại tồn kho khi hủy đơn
    public void restock(long orderId) {

        jdbc.update("UPDATE san_pham SET so_luong_ton=so_luong_ton + (SELECT COALESCE(SUM(ct.so_luong),0) FROM chi_tiet_don_hang ct WHERE ct.san_pham_id=san_pham.san_pham_id AND ct.don_hang_id=?) WHERE san_pham_id IN (SELECT san_pham_id FROM chi_tiet_don_hang WHERE don_hang_id=?)", orderId, orderId);
    
        // MENS_SIZE_STOCK_V1: hoàn lại đúng size, không hoàn trùng.
        sizeInventory.restoreForCanceledOrder(orderId);
    }

    // Cập nhật trạng thái đơn hàng
    public void updateStatus(long id, String status) {

        jdbc.update(
            "UPDATE don_hang SET trang_thai=?, " +
            "trang_thai_thanh_toan=CASE WHEN ?='HOAN_TAT' AND phuong_thuc_thanh_toan='COD' " +
            "THEN 'DA_THANH_TOAN' ELSE trang_thai_thanh_toan END, " +
            "thoi_gian_thanh_toan=CASE WHEN ?='HOAN_TAT' AND phuong_thuc_thanh_toan='COD' " +
            "THEN COALESCE(thoi_gian_thanh_toan,CURRENT_TIMESTAMP) ELSE thoi_gian_thanh_toan END " +
            "WHERE don_hang_id=?",
            status,
            status,
            status,
            id
        );
        mensCommerce.onStatusChanged(id, status);
    }

    public java.util.Optional<ShopOrder> findOwnedByCode(String code, long accountId) {
        return jdbc.query("SELECT * FROM don_hang WHERE ma_don_hang=? AND tai_khoan_id=?", ORDER, code, accountId).stream().findFirst();
    }

    public java.util.Optional<ShopOrder> findGuestByCode(String code) {
        return jdbc.query("SELECT * FROM don_hang WHERE ma_don_hang=? AND tai_khoan_id IS NULL", ORDER, code).stream().findFirst();
    }

    public List<ShopOrder> forAccount(long accountId) {
        return jdbc.query("SELECT * FROM don_hang WHERE tai_khoan_id=? ORDER BY don_hang_id DESC LIMIT 200", ORDER, accountId);
    }

    public long totalDue(long orderId) {
        Long total = jdbc.queryForObject("SELECT tong_tien FROM don_hang WHERE don_hang_id=?", Long.class, orderId);
        if (total==null) throw new IllegalArgumentException("Không tìm thấy tổng tiền đơn hàng");
        return total;
    }

    // Đếm tổng số đơn hàng
    public long countOrders() {

        return jdbc.queryForObject(
            "SELECT COUNT(*) FROM don_hang",
            Long.class
        );
    }

    // Tính doanh thu từ các đơn hoàn tất
    public long totalRevenue() {

        return jdbc.queryForObject(
            "SELECT COALESCE(SUM(tong_tien),0) " +
            "FROM don_hang WHERE trang_thai='HOAN_TAT'",
            Long.class
        );
    }
}
