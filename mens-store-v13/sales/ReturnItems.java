package com.example.mens_store.service;

import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.MultiValueMap;

@Service
public class ReturnItems {
    private final JdbcTemplate db;
    public ReturnItems(JdbcTemplate db) { this.db=db; }

    @PostConstruct
    void schema() {
        db.execute("""
            CREATE TABLE IF NOT EXISTS ms_return_items (
              request_id BIGINT NOT NULL, order_id BIGINT NOT NULL, line_id BIGINT NOT NULL,
              product_id BIGINT NOT NULL, product_name VARCHAR(255) NOT NULL, size_label VARCHAR(80) NOT NULL,
              quantity INT NOT NULL, unit_price DECIMAL(15,0) NOT NULL,
              PRIMARY KEY (request_id,line_id), INDEX ix_return_order (order_id)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """);
    }
    public record Item(long id,long productId,String name,String size,int count,long price) {
        public String label() {
            return name+(size==null || size.isBlank() || "DEFAULT".equals(size) ? "" : " · "+size);
        }
        public String summary() {return label()+" × "+count;}
    }
    public static final int DAYS=3;
    static boolean eligible(LocalDateTime delivery,LocalDateTime now) {
        return delivery!=null && !delivery.isAfter(now) && !delivery.plusDays(DAYS).isBefore(now);
    }
    static List<Item> bought(JdbcTemplate db,long orderId) {
        return db.query("""
            SELECT chi_tiet_don_hang_id,san_pham_id,ten_san_pham,COALESCE(l.kich_co,''),so_luong,don_gia
            FROM chi_tiet_don_hang l WHERE don_hang_id=? ORDER BY chi_tiet_don_hang_id
            """,(r,n)->new Item(r.getLong(1),r.getLong(2),r.getString(3),r.getString(4),r.getInt(5),r.getLong(6)),orderId);
    }
    public List<Item> choices(long orderId) {return bought(db,orderId);}
    static List<Item> select(List<Item> lines,MultiValueMap<String,String> form) {
        var allowed=new HashMap<String,Item>();
        for(var line:lines) allowed.put("return_"+line.id(),line);
        List<Item> selected=new ArrayList<>();
        for(var field:form.entrySet()){
            if(!field.getKey().startsWith("return_")) continue;
            Item item=allowed.get(field.getKey());
            if(item==null || field.getValue().size()!=1)
                throw new IllegalArgumentException("Vui lòng chỉ chọn sản phẩm thuộc đơn hàng này.");
            String raw=field.getValue().getFirst();
            if(raw==null || !raw.matches("[0-9]{1,9}") || Integer.parseInt(raw)>item.count())
                throw new IllegalArgumentException("Số lượng gửi lại phải là số nguyên từ 0 đến số lượng đã mua.");
            int qty=Integer.parseInt(raw);
            if(qty>0) selected.add(new Item(item.id(),item.productId(),item.name(),item.size(),qty,item.price()));
        }
        if(selected.isEmpty()) throw new IllegalArgumentException("Hãy nhập số lượng cho ít nhất một sản phẩm cần đổi hoặc trả.");
        return selected;
    }
    // Called inside the same transaction as the locked order and its one return request.
    static void record(JdbcTemplate db,long orderId,MultiValueMap<String,String> form){
        var selected=select(bought(db,orderId),form);
        Long request=db.queryForObject("SELECT id FROM mens_care_requests WHERE order_id=? AND kind IN ('RETURN','EXCHANGE')",Long.class,orderId);
        for(var item:selected) db.update("""
            INSERT INTO ms_return_items(request_id,order_id,line_id,product_id,product_name,size_label,quantity,unit_price)
            VALUES(?,?,?,?,?,?,?,?)
            """,request,orderId,item.id(),item.productId(),item.name(),item.size(),item.count(),item.price());
    }
    public static Map<Long,List<String>> summaries(NamedParameterJdbcTemplate db,Collection<Long> orders) {
        var result=new HashMap<Long,List<String>>();
        if(!orders.isEmpty()) db.query("""
            SELECT order_id,line_id,product_id,product_name,size_label,quantity,unit_price
            FROM ms_return_items WHERE order_id IN (:ids) ORDER BY order_id,line_id
            """,Map.of("ids",orders),(RowCallbackHandler) r->{
                var item=new Item(r.getLong(2),r.getLong(3),r.getString(4),r.getString(5),r.getInt(6),r.getLong(7));
                result.computeIfAbsent(r.getLong(1),k->new ArrayList<>()).add(item.summary());
            });
        return result;
    }
    public List<String> forOrder(long id) {
        return summaries(new NamedParameterJdbcTemplate(db),List.of(id)).getOrDefault(id,List.of());
    }
    public Map<Long,List<String>> forOrders(Collection<Long> ids) {
        return summaries(new NamedParameterJdbcTemplate(db),ids);
    }
}
