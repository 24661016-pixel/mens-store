package com.example.mens_store.service;

import java.util.*;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import com.example.mens_store.service.PurchaseService.*;

@Component
public class PurchaseStock {
    private final JdbcTemplate db;
    public PurchaseStock(JdbcTemplate db){this.db=db;}
    private static final boolean SIZED=/*SIZES*/false;
    public List<Option> options(){
        var sizes=new HashMap<Integer,List<String>>();
        if(SIZED)db.query("""
            SELECT san_pham_id,size_code FROM mens_size_stock
            ORDER BY san_pham_id,FIELD(size_code,'S','M','L','XL','XXL','28','29','30','31','32','33','34','36','THEO_MAU'),size_code
            """,(RowCallbackHandler)r->sizes.computeIfAbsent(r.getInt(1),k->new ArrayList<>()).add(r.getString(2)));
        return db.query("""
            SELECT san_pham_id,ma_san_pham,ten_san_pham,gia_ban,so_luong_ton
            FROM san_pham WHERE trang_thai=1 ORDER BY ma_san_pham
            """,(r,n)->new Option(r.getInt(1),r.getString(2),r.getString(3),r.getLong(4),r.getInt(5),
                sizes.getOrDefault(r.getInt(1),List.of("ALL")),SIZED&&!sizes.containsKey(r.getInt(1))));
    }
    // Called after the parent product has been locked, in the purchase transaction.
    void receive(Option p,List<Input> rows,long id,String user){
        var before=new HashMap<String,Integer>();
        if(SIZED)db.query("SELECT size_code,quantity FROM mens_size_stock WHERE san_pham_id=? FOR UPDATE",
            (RowCallbackHandler)r->before.put(r.getString(1),r.getInt(2)),p.id());
        if(!before.isEmpty()&&before.values().stream().mapToLong(Integer::longValue).sum()!=p.total())
            throw new IllegalArgumentException("Tồn theo size của "+p.sku()+" lệch tổng tồn. Kiểm tra lại trước khi nhập.");
        long total=p.total()+rows.stream().mapToLong(Input::qty).sum();
        if(total>1_000_000)throw new IllegalArgumentException("Tổng tồn của "+p.sku()+" vượt 1.000.000 sản phẩm.");
        for(Input row:rows){
            String size=row.size();
            if(before.isEmpty()&&"ALL".equals(size))continue;
            if(!before.containsKey(size))throw new IllegalArgumentException("Size không khớp với kho của "+p.sku()+". Kiểm tra lại phiếu.");
            int old=before.get(size),next=old+row.qty();
            int changed=db.update("UPDATE mens_size_stock SET quantity=? WHERE san_pham_id=? AND size_code=?",next,p.id(),size);
            if(changed!=1)throw new IllegalStateException("Không cập nhật được size.");
            db.update("""
                INSERT INTO mens_size_stock_audit(san_pham_id,size_code,before_qty,after_qty,reason,changed_by)
                VALUES(?,?,?,?,?,?)
                """,p.id(),size,old,next,"Nhập kho theo phiếu PN-"+String.format(Locale.ROOT,"%06d",id),
                user.substring(0,Math.min(user.length(),120)));
        }
        if(db.update("UPDATE san_pham SET so_luong_ton=? WHERE san_pham_id=?",total,p.id())!=1)
            throw new IllegalStateException("Không cập nhật được tổng tồn.");
    }
}
