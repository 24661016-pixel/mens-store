package com.example.mens_store.repository;

import com.example.mens_store.service.RevenueService.Report;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Repository
public class ReceiptRepository {
    private final NamedParameterJdbcTemplate db;
    public ReceiptRepository(NamedParameterJdbcTemplate db){this.db=db;}
    private static final int LIMIT=10;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final boolean EVENTS=/*EVENTS*/false;
    private static final boolean TRACKING=/*TRACKING*/false;
    public record Product(int id,String sku,String name,String size,long units,long price,long gross){}
    public record Receipt(long id,String code,Long account,String customer,String receiver,String phone,String state,
                          LocalDateTime placed,LocalDateTime dispatched,LocalDateTime delivered,
                          String carrier,String waybill,String reference,String payment,LocalDateTime confirmed,
                          long amount,String bankRef,List<Product> items,
                          Long refunded,String refundMethod,LocalDateTime refundedAt,String saleMethod){
        public String refundLabel(){return "CASH".equals(refundMethod)?"Tiền mặt":"Chuyển khoản";}
        public String saleLabel(){return "COD".equals(saleMethod)?"Tiền mặt (COD)":"Chuyển khoản";}
        public String at(LocalDateTime value){return value==null?"Chưa ghi nhận":DATE.format(value);}
        public String status(){
            return switch(state){
                case "HOAN_TAT" -> "Đã giao";
                case "DANG_GIAO" -> "Đang giao";
                case "DA_XAC_NHAN" -> "Đã xác nhận";
                default -> "Chờ xác nhận";
            };
        }
        public long adjustment(){
            return items.isEmpty()?0:amount-items.stream().mapToLong(Product::gross).sum();
        }
        public boolean paid(){return "DA_THANH_TOAN".equals(payment);}
        public String collection(){
            return paid()?"Đã thu":("CHO_KIEM_TRA".equals(payment)?"Chờ kiểm tra":"Chưa thu");
        }
    }
    public record Total(String code,String title,long count,long confirmed,long money,long pending){
        public long outstanding(){return count-confirmed;}
    }
    public record Ledger(String base,String period,String basis,String channel,Integer product,String name,
                         List<Total> tabs,Total active,int page,int pages,List<Receipt> orders){
        public String url(String via,String time,Integer sku,int index){
            return base+"&via="+via+"&basis="+time+(sku==null?"":"&item="+sku)+"&sheet="+index+"#receipts";
        }
        public String productLink(int id){return url("auto","placed",id,1);}
        public String tab(String code){return url(code,basis,product,1);}
        public String by(String time){return url("RETURN".equals(channel)?"auto":channel,time,product,1);}
        public String clear(){return url("auto",basis,null,1);}
        public String go(int index){return url(channel,basis,product,index);}
    }
    public record Span(LocalDateTime start,LocalDateTime stop){}
    public static Span interval(Report report){
        var window=report.window();
        LocalDateTime start=window.from().atStartOfDay(), stop=window.to().plusDays(1).atStartOfDay();
        if(report.focus()==null)return new Span(start,stop);
        int i=report.focus().index();
        LocalDateTime a,b;
        switch(window.group()){
            case "hour" -> {a=start.plusHours(i);b=a.plusHours(1);}
            case "day" -> {a=start.plusDays(i);b=a.plusDays(1);}
            case "month" -> {a=start.withDayOfMonth(1).plusMonths(i);b=a.plusMonths(1);}
            default -> {a=start.withDayOfYear(1).plusYears(i);b=a.plusYears(1);}
        }
        return new Span(a.isBefore(start)?start:a,b.isAfter(stop)?stop:b);
    }
    private static String event(String state){
        return EVENTS ? "(SELECT MAX(ev.happened_at) FROM mens_order_events ev WHERE ev.order_id=d.don_hang_id AND ev.event_type='"+state+"')" : "NULL";
    }
    private static int number(String raw){
        try{return Integer.parseInt(raw);}catch(NumberFormatException e){return 0;}
    }
    private static String masked(String phone){
        return phone==null||phone.length()<5?"—":"•••• "+phone.substring(phone.length()-4);
    }
    private static String ref(String raw){return raw==null||raw.isBlank()?"":raw;}
    @Transactional(readOnly=true)
    public Ledger find(Report report,Map<String,String> query){
        var range=interval(report);
        var params=new HashMap<String,Object>();
        params.put("start",range.start());params.put("stop",range.stop());
        String basis=query.getOrDefault("basis","placed");
        if(!Set.of("placed","delivered","paid").contains(basis))basis="placed";
        String stamp=switch(basis){
            case "delivered" -> event("HOAN_TAT");
            case "paid" -> "d.thoi_gian_thanh_toan";
            default -> "d.thoi_gian_dat";
        };
        String condition="paid".equals(basis)
            ? "d.trang_thai<>'DA_HUY' AND d.trang_thai_thanh_toan='DA_THANH_TOAN'"
            : "d.trang_thai='HOAN_TAT'";
        String where=" WHERE "+condition+" AND "+stamp+">=:start AND "+stamp+"<:stop ";
        String returns=" WHERE f.refunded_at>=:start AND f.refunded_at<:stop ";
        int id=number(query.get("item"));
        String name=null;
        if(id>0){
            params.put("item",id);
            String itemFilter=" AND EXISTS (SELECT 1 FROM chi_tiet_don_hang fl WHERE fl.don_hang_id=d.don_hang_id AND fl.san_pham_id=:item) ";
            where+=itemFilter; returns+=itemFilter;
            name=db.queryForList("SELECT ten_san_pham FROM san_pham WHERE san_pham_id=:item",params,String.class)
                   .stream().findFirst().orElse("Mẫu #"+id);
        }
        // Aggregate orders before joining lines so an order with multiple sizes is counted once.
        var byMethod=new HashMap<String,Total>();
        String totals="""
          SELECT d.phuong_thuc_thanh_toan,COUNT(*),
            SUM(CASE WHEN d.trang_thai_thanh_toan='DA_THANH_TOAN' THEN 1 ELSE 0 END),
            SUM(CASE WHEN d.trang_thai_thanh_toan='DA_THANH_TOAN' THEN d.tong_tien ELSE 0 END),
            SUM(CASE WHEN d.trang_thai_thanh_toan='DA_THANH_TOAN' THEN 0 ELSE d.tong_tien END)
          FROM don_hang d
          """+where+" GROUP BY d.phuong_thuc_thanh_toan";
        for(var row:db.query(totals,params,(r,n)->new Total(r.getString(1),"COD".equals(r.getString(1))?"Tiền mặt":"Chuyển khoản",
                r.getLong(2),r.getLong(3),r.getLong(4),r.getLong(5))))byMethod.put(row.code(),row);
        var cash=byMethod.getOrDefault("COD",new Total("COD","Tiền mặt",0,0,0,0));
        var wire=byMethod.getOrDefault("CHUYEN_KHOAN",new Total("CHUYEN_KHOAN","Chuyển khoản",0,0,0,0));
        Total returned=db.queryForObject("""
            SELECT COUNT(*),COALESCE(SUM(f.amount),0) FROM ms_order_refunds f
            JOIN don_hang d ON d.don_hang_id=f.order_id
            """+returns,params,(r,n)->new Total("RETURN","Trả hàng",r.getLong(1),r.getLong(1),r.getLong(2),0));
        var active=switch(query.getOrDefault("via","auto")){
            case "RETURN" -> returned;
            case "COD" -> cash;
            case "CHUYEN_KHOAN" -> wire;
            default -> cash.count()>0?cash:wire.count()>0?wire:returned.count()>0?returned:cash;
        };
        int pages=(int)Math.max(1,(active.count()+LIMIT-1)/LIMIT);
        int page=Math.max(1,Math.min(pages,number(query.get("sheet"))));
        params.put("via",active.code());
        params.put("offset",(page-1)*LIMIT);
        boolean showReturns="RETURN".equals(active.code());
        String filter=showReturns?returns:where+" AND d.phuong_thuc_thanh_toan=:via ";
        String sql="""
            SELECT d.don_hang_id,d.ma_don_hang,d.tai_khoan_id,COALESCE(a.ho_ten,d.ten_nguoi_nhan),
                d.ten_nguoi_nhan,d.sdt_nguoi_nhan,d.trang_thai,d.thoi_gian_dat,
            """+event("DANG_GIAO")+","+event("HOAN_TAT")+","+
            (EVENTS?"sh.carrier,sh.carrier_tracking,":"NULL,NULL,")+(TRACKING?"tr.internal_code,":"NULL,")+"""
                d.trang_thai_thanh_toan,d.thoi_gian_thanh_toan,d.tong_tien,d.ma_giao_dich_ngan_hang,
                f.amount,f.method,f.refunded_at,d.phuong_thuc_thanh_toan
            FROM don_hang d LEFT JOIN tai_khoan a ON a.tai_khoan_id=d.tai_khoan_id
            LEFT JOIN ms_order_refunds f ON f.order_id=d.don_hang_id
            """+(EVENTS?" LEFT JOIN mens_order_shipping sh ON sh.order_id=d.don_hang_id ":"")+
              (TRACKING?" LEFT JOIN mens_internal_tracking tr ON tr.order_id=d.don_hang_id ":"")+filter+
            " ORDER BY "+(showReturns?"f.refunded_at":stamp)+" DESC,d.don_hang_id DESC LIMIT "+LIMIT+" OFFSET :offset";
        var orders=db.query(sql,params,(r,n)->new Receipt(r.getLong(1),r.getString(2),r.getObject(3,Long.class),
            r.getString(4),r.getString(5),masked(r.getString(6)),r.getString(7),r.getObject(8,LocalDateTime.class),
            EVENTS?r.getObject(9,LocalDateTime.class):null,EVENTS?r.getObject(10,LocalDateTime.class):null,
            ref(r.getString(11)),ref(r.getString(12)),ref(r.getString(13)),r.getString(14),
            r.getObject(15,LocalDateTime.class),r.getLong(16),ref(r.getString(17)),new ArrayList<>(),
            r.getObject(18,Long.class),r.getString(19),r.getObject(20,LocalDateTime.class),r.getString(21)));
        if(!orders.isEmpty()){
            var lines=new HashMap<Long,List<Product>>();
            orders.forEach(o->lines.put(o.id(),o.items()));
            String details="""
                SELECT l.don_hang_id,l.san_pham_id,p.ma_san_pham,l.ten_san_pham, /*RECEIPT_SIZE*/,
                       l.so_luong,l.don_gia,l.thanh_tien
                FROM chi_tiet_don_hang l LEFT JOIN san_pham p ON p.san_pham_id=l.san_pham_id
                WHERE l.don_hang_id IN (:orders) ORDER BY l.don_hang_id,l.chi_tiet_don_hang_id
                """;
            db.query(details,Map.of("orders",lines.keySet()),(org.springframework.jdbc.core.RowCallbackHandler)r->{
                String size=ref(r.getString(5));
                lines.get(r.getLong(1)).add(new Product(r.getInt(2),ref(r.getString(3)),r.getString(4),
                        size.isEmpty()||"DEFAULT".equals(size)?"—":size,r.getLong(6),r.getLong(7),r.getLong(8)));
            });
        }
        String base=report.window().link(false,report.focus()==null?null:report.focus().index());
        String period=range.start().format(DATE)+" – "+range.stop().minusSeconds(1).format(DATE);
        return new Ledger(base,period,basis,active.code(),id>0?id:null,name,List.of(cash,wire,returned),active,page,pages,orders);
    }
}
