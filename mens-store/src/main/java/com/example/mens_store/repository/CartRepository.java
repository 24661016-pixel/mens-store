package com.example.mens_store.repository;

import com.example.mens_store.model.CartKey;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.context.annotation.DependsOn;
import java.util.LinkedHashMap;
import java.util.Map;

@Repository
@DependsOn("sizeSchema")
public class CartRepository {
    private final JdbcTemplate jdbc;
    public CartRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public void lockOwner(long id) {
        if (jdbc.query("SELECT tai_khoan_id FROM tai_khoan WHERE tai_khoan_id=? AND trang_thai=1 FOR UPDATE", (rs,n)->rs.getLong(1), id).isEmpty())
            throw new IllegalArgumentException("Tài khoản không còn hoạt động");
    }
    public Map<CartKey,Integer> values(long id) {
        Map<CartKey,Integer> result = new LinkedHashMap<>();
        jdbc.query("SELECT san_pham_id,'' AS kich_co,so_luong FROM gio_hang WHERE tai_khoan_id=? UNION ALL SELECT san_pham_id,kich_co,so_luong FROM gio_hang_kich_co WHERE tai_khoan_id=? ORDER BY san_pham_id,kich_co",
            (org.springframework.jdbc.core.RowCallbackHandler) rs -> result.put(new CartKey(rs.getInt(1),rs.getString(2)),rs.getInt(3)), id,id);
        return result;
    }
    // All writes are serialized by the account row lock. Legacy entries are removed only explicitly.
    public void set(long id, CartKey key, int qty) {
        if (key.size().isEmpty()) {
            if(qty == 0) jdbc.update("DELETE FROM gio_hang WHERE tai_khoan_id=? AND san_pham_id=?",id,key.productId());
            else jdbc.update("UPDATE gio_hang SET so_luong=?,updated_at=CURRENT_TIMESTAMP WHERE tai_khoan_id=? AND san_pham_id=?",qty,id,key.productId());
            return;
        }
        if(qty == 0) jdbc.update("DELETE FROM gio_hang_kich_co WHERE tai_khoan_id=? AND san_pham_id=? AND kich_co=?",id,key.productId(),key.size());
        else jdbc.update("INSERT INTO gio_hang_kich_co(tai_khoan_id,san_pham_id,kich_co,so_luong) VALUES(?,?,?,?) ON DUPLICATE KEY UPDATE so_luong=?",id,key.productId(),key.size(),qty,qty);
    }
    public void clear(long id) {
        jdbc.update("DELETE FROM gio_hang WHERE tai_khoan_id=?",id);
        jdbc.update("DELETE FROM gio_hang_kich_co WHERE tai_khoan_id=?",id);
    }
}
