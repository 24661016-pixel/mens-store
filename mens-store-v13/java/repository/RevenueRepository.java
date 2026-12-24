package com.example.mens_store.repository;

import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.function.Consumer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

@Repository
public class RevenueRepository {
    private final JdbcTemplate jdbc;
    public RevenueRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    public record Line(long orderId,LocalDateTime placed,long paid,int productId,String sku,String name,
                       String size,long units,long gross,String method,boolean confirmed) {}
    public record Refund(LocalDateTime refundedAt,long amount) {}
    public void refunds(LocalDateTime start,LocalDateTime stop,Consumer<Refund> consume){
        jdbc.query("""
            SELECT refunded_at,amount FROM ms_order_refunds
            WHERE refunded_at>=? AND refunded_at<?
            """,(RowCallbackHandler)rs->consume.accept(new Refund(rs.getObject(1,LocalDateTime.class),rs.getLong(2))),
            start,stop);
    }

    // Process one order at a time. LEFT JOIN keeps the paid total visible for incomplete historical imports.
    public void read(LocalDateTime start,LocalDateTime endExclusive,Consumer<Line> consume){
        String sql="""
            SELECT d.don_hang_id,d.thoi_gian_dat,d.tong_tien,l.san_pham_id,p.ma_san_pham,
                   l.ten_san_pham, /*SIZE_COLUMN*/ AS variant,l.so_luong,l.thanh_tien,
                   d.phuong_thuc_thanh_toan,d.trang_thai_thanh_toan
            FROM don_hang d
            LEFT JOIN chi_tiet_don_hang l ON l.don_hang_id=d.don_hang_id
            LEFT JOIN san_pham p ON p.san_pham_id=l.san_pham_id
            WHERE d.trang_thai='HOAN_TAT' AND d.thoi_gian_dat>=? AND d.thoi_gian_dat<?
            ORDER BY d.thoi_gian_dat,d.don_hang_id,l.chi_tiet_don_hang_id
            """;
        jdbc.query(sql, (RowCallbackHandler)(ResultSet rs)->consume.accept(new Line(
            rs.getLong(1),rs.getObject(2,LocalDateTime.class),rs.getLong(3),rs.getInt(4),rs.getString(5),
            rs.getString(6),rs.getString(7),rs.getLong(8),rs.getLong(9),rs.getString(10),
            "DA_THANH_TOAN".equals(rs.getString(11)))),start,endExclusive);
    }
}
