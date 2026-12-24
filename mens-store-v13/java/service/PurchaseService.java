package com.example.mens_store.service;

import com.example.mens_store.dto.SalesWindow;
import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class PurchaseService {
    private final JdbcTemplate db;
    private final PurchaseStock stock;
    public PurchaseService(JdbcTemplate db,PurchaseStock stock){this.db=db;this.stock=stock;}
    public record Option(int id,String sku,String name,long price,int total,List<String> sizes,boolean allocatable){}
    public record Input(int product,String size,int qty,long base,BigDecimal rate,long sale){}
    public record Amount(long tax,long cost,long profit,long baseTotal,long taxTotal,long costTotal,long saleTotal,long profitTotal){}
    public record Line(long id,LocalDate date,String supplier,String invoice,String note,String sku,String name,
                       String size,int qty,long base,BigDecimal rate,long sale,Amount calc,boolean repriced){
        public String code(){return "PN-"+String.format(Locale.ROOT,"%06d",id);}
        public String day(){return date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));}
        public String label(){return size.equals("THEO_MAU")?"Freesize":size.equals("ALL")?"Tổng kho":size;}
        public String taxLabel(){return rate.stripTrailingZeros().toPlainString()+"%";}
        public BigDecimal margin(){return BigDecimal.valueOf(calc.profit()).movePointRight(2).divide(BigDecimal.valueOf(sale),1,RoundingMode.HALF_UP);}
    }
    public record Log(List<Line> lines,long documents,long units,long base,long tax,long cost,long retail,long profit){}
    public List<Option> options(){return stock.options();}
    public static Amount calculate(Input in){
        if(in.qty()<1||in.qty()>1_000_000)throw new IllegalArgumentException("Số lượng nhập phải từ 1 đến 1.000.000.");
        if(in.base()<0||in.base()>999_999_999_999L||in.sale()<1||in.sale()>999_999_999_999L)
            throw new IllegalArgumentException("Giá gốc không âm, giá bán phải lớn hơn 0 và tối đa 12 chữ số.");
        if(in.rate()==null||in.rate().signum()<0||in.rate().compareTo(BigDecimal.valueOf(100))>0||in.rate().scale()>2)
            throw new IllegalArgumentException("Thuế suất từ 0 đến 100%, tối đa hai chữ số thập phân.");
        long tax=in.rate().multiply(BigDecimal.valueOf(in.base())).movePointLeft(2).setScale(0,RoundingMode.HALF_UP).longValueExact();
        long cost=Math.addExact(in.base(),tax),profit=in.sale()-cost;
        long q=in.qty();
        return new Amount(tax,cost,profit,in.base()*q,tax*q,cost*q,in.sale()*q,profit*q);
    }
    static String clean(String value,int max){
        String v=value==null?"":value.strip();
        if(v.length()>max||v.codePoints().anyMatch(Character::isISOControl))throw new IllegalArgumentException("Thông tin phiếu quá dài hoặc có ký tự không hợp lệ.");
        return v;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public long save(String token,LocalDate day,String vendor,String invoice,String note,List<Input> rows,boolean reprice,String actor){
        if(token==null||!token.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))
            throw new IllegalArgumentException("Phiếu chưa có mã hợp lệ. Mở lại trang Nhập hàng.");
        if(day==null||day.getYear()<2000||day.isAfter(LocalDate.now(SalesWindow.ZONE)))throw new IllegalArgumentException("Ngày nhập phải nằm trong khoảng từ năm 2000 đến hôm nay.");
        String supplier=clean(vendor,120),ref=clean(invoice,64),memo=clean(note,255);
        if(supplier.isEmpty())throw new IllegalArgumentException("Nhập tên nhà cung cấp.");
        if(rows.isEmpty()||rows.size()>100)throw new IllegalArgumentException("Mỗi phiếu có từ 1 đến 100 dòng.");
        var groups=new TreeMap<Integer,List<Input>>();
        long totalCost=0,totalRetail=0;
        var seen=new HashSet<String>();
        for(Input row:rows){
            if(row.size()==null||!row.size().matches("[A-Za-z0-9_]{1,24}"))throw new IllegalArgumentException("Size không hợp lệ.");
            Amount a=calculate(row);
            totalCost=Math.addExact(totalCost,a.costTotal());
            totalRetail=Math.addExact(totalRetail,a.saleTotal());
            if(Math.max(totalCost,totalRetail)>999_999_999_999_999L)throw new IllegalArgumentException("Tổng tiền vượt độ chính xác của Excel. Hãy chia thành các phiếu nhỏ hơn.");
            if(!seen.add(row.product()+"/"+row.size()))throw new IllegalArgumentException("Trùng sản phẩm và size trên phiếu. Hãy gộp số lượng vào một dòng.");
            groups.computeIfAbsent(row.product(),k->new ArrayList<>()).add(row);
        }
        var key=new GeneratedKeyHolder();
        db.update(conn->{
            var stmt=conn.prepareStatement("""
                INSERT INTO ms_purchases(token,purchased_on,supplier,invoice_ref,memo,repriced,recorded_at,recorded_by)
                VALUES(?,?,?,?,?,?,?,?)
                """,java.sql.Statement.RETURN_GENERATED_KEYS);
            stmt.setString(1,token);stmt.setObject(2,day);stmt.setString(3,supplier);
            stmt.setString(4,ref.isEmpty()?null:ref);stmt.setString(5,memo);stmt.setBoolean(6,reprice);
            stmt.setObject(7,LocalDateTime.now(SalesWindow.ZONE));stmt.setString(8,actor);
            return stmt;
        },key);
        long id=Objects.requireNonNull(key.getKey()).longValue();
        // Lock all products in the same order and recalculate against the actual balance.
        for(var group:groups.entrySet()){
            int product=group.getKey();
            var opt=db.query("SELECT ma_san_pham,ten_san_pham,so_luong_ton FROM san_pham WHERE san_pham_id=? AND trang_thai=1 FOR UPDATE",
                (rs,n)->new Option(product,rs.getString(1),rs.getString(2),0,rs.getInt(3),List.of(),false),product)
                .stream().findFirst().orElseThrow(()->new IllegalArgumentException("Sản phẩm không tồn tại hoặc đã ngừng bán."));
            long price=group.getValue().get(0).sale();
            for(var row:group.getValue()){
                if(reprice&&row.sale()!=price)throw new IllegalArgumentException("Các size của "+opt.sku()+" phải có cùng giá bán nếu cập nhật giá trên web.");
                db.update("""
                    INSERT INTO ms_purchase_items(purchase_id,product_id,sku,product_name,size_code,units,unit_base,tax_rate,unit_sale)
                    VALUES(?,?,?,?,?,?,?,?,?)
                    """,id,product,opt.sku(),opt.name(),row.size(),row.qty(),row.base(),row.rate(),row.sale());
            }
            stock.receive(opt,group.getValue(),id,actor);
            if(reprice)db.update("UPDATE san_pham SET gia_ban=? WHERE san_pham_id=?",price,product);
        }
        return id;
    }
    @Transactional(readOnly=true)
    public Log history(SalesWindow window){
        var lines=db.query("""
            SELECT h.id,h.purchased_on,h.supplier,COALESCE(h.invoice_ref,''),h.memo,
                   l.sku,l.product_name,l.size_code,l.units,l.unit_base,l.tax_rate,l.unit_sale,h.repriced
            FROM ms_purchases h JOIN ms_purchase_items l ON l.purchase_id=h.id
            WHERE h.purchased_on>=? AND h.purchased_on<=? ORDER BY h.purchased_on DESC,h.id DESC,l.id
            """,(r,n)->{
                Input i=new Input(0,r.getString(8),r.getInt(9),r.getLong(10),r.getBigDecimal(11),r.getLong(12));
                return new Line(r.getLong(1),r.getObject(2,LocalDate.class),r.getString(3),r.getString(4),r.getString(5),
                   r.getString(6),r.getString(7),i.size(),i.qty(),i.base(),i.rate(),i.sale(),calculate(i),r.getBoolean(13));
            },window.from(),window.to());
        long count=0,previous=-1,units=0,cost=0,tax=0,retail=0;
        for(Line l:lines){
            if(l.id()!=previous){count++;previous=l.id();}
            units=Math.addExact(units,l.qty());
            cost=Math.addExact(cost,l.calc().costTotal());
            tax=Math.addExact(tax,l.calc().taxTotal());
            retail=Math.addExact(retail,l.calc().saleTotal());
        }
        return new Log(lines,count,units,cost-tax,tax,cost,retail,retail-cost);
    }
}
