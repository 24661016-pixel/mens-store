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

    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final boolean EVENTS=/*EVENTS*/false;
    public record Product(int id,String name,String size,long units,long price){}
    public record Receipt(long id,String code,Long account,String customer,String receiver,String state,
                          LocalDateTime delivered,String payment,long amount,List<Product> items,
                          Long refunded,String refundMethod,LocalDateTime refundedAt,String saleMethod,boolean saleInPeriod,
                          boolean refundInPeriod,String returnState,List<String> returnedItems){
        public long received(){return saleInPeriod && paid()?amount:0;}
        public long repaid(){return refundInPeriod && refunded!=null?refunded:0;}
        public long net(){return received()-repaid();}
        public String progress(){
            if(refunded!=null)return "Đã hoàn tiền";
            if(returnState==null)return "";
            return switch(returnState){
                case "TU_CHOI" -> "Từ chối";
                case "HOAN_THANH" -> "Đã nhận hàng";
                case "CHAP_NHAN" -> "Đã duyệt";
                default -> "Chờ xử lý";
            };
        }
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
        public long received(){return orders.stream().mapToLong(Receipt::received).sum();}
        public long repaid(){return orders.stream().mapToLong(Receipt::repaid).sum();}
        public long net(){return received()-repaid();}
        public String url(String via,String time,Integer sku,int index){
            return base+"&via="+via+"&basis="+time+(sku==null?"":"&item="+sku)+"&sheet="+index+"#receipts";
        }
        public String productLink(int id){return url("auto","placed",id,1);}
        public String tab(String code){return url(code,basis,product,1);}
        public String by(String time){return url(channel,time,product,1);}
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
        String where=condition+" AND "+stamp+">=:start AND "+stamp+"<:stop ";
        String returns="f.refunded_at>=:start AND f.refunded_at<:stop ";
        int id=number(query.get("item"));
        String name=null;
        if(id>0){
            params.put("item",id);
            String itemFilter=" AND EXISTS (SELECT 1 FROM chi_tiet_don_hang fl WHERE fl.don_hang_id=d.don_hang_id AND fl.san_pham_id=:item) ";
            where+=itemFilter; returns+=itemFilter;
            name=db.queryForList("SELECT ten_san_pham FROM san_pham WHERE san_pham_id=:item",params,String.class)
                   .stream().findFirst().orElse("Mẫu #"+id);
        }
        // Keep one row per order, including a refund for an order sold in an earlier period.
        String channel=query.getOrDefault("via","ALL");
        if(!Set.of("COD","CHUYEN_KHOAN","RETURN").contains(channel))channel="ALL";
        String sales="("+where+")";
        String refunds="("+returns+")";
        boolean showReturns="RETURN".equals(channel);
        params.put("via",channel);
        String filter=" WHERE "+switch(channel){
            case "ALL" -> sales+" OR "+refunds;
            case "RETURN" -> refunds;
            default -> "("+sales+" OR "+refunds+") AND d.phuong_thuc_thanh_toan=:via";
        };
        String sorting=showReturns?"f.refunded_at":"CASE WHEN "+sales+" THEN "+stamp+" ELSE f.refunded_at END";
        String sql="""
            SELECT d.don_hang_id,d.ma_don_hang,d.tai_khoan_id,COALESCE(a.ho_ten,d.ten_nguoi_nhan),
                d.ten_nguoi_nhan,d.trang_thai,d.trang_thai_thanh_toan,d.tong_tien,
                f.amount,f.method,f.refunded_at,d.phuong_thuc_thanh_toan,cr.status,
                %s AS delivered,%s AS in_sale,%s AS in_refund
            FROM don_hang d LEFT JOIN tai_khoan a ON a.tai_khoan_id=d.tai_khoan_id
            LEFT JOIN ms_order_refunds f ON f.order_id=d.don_hang_id
            LEFT JOIN mens_care_requests cr ON cr.order_id=d.don_hang_id AND cr.kind='RETURN'
            """.formatted(event("HOAN_TAT"),sales,refunds)+filter+" ORDER BY "+sorting+" DESC,d.don_hang_id DESC";
        var orders=db.query(sql,params,(r,n)->new Receipt(r.getLong(1),r.getString(2),r.getObject(3,Long.class),
            r.getString(4),r.getString(5),r.getString(6),r.getObject("delivered",LocalDateTime.class),
            r.getString(7),r.getLong(8),new ArrayList<>(),r.getObject(9,Long.class),r.getString(10),
            r.getObject(11,LocalDateTime.class),r.getString(12),r.getBoolean("in_sale"),r.getBoolean("in_refund"),
            r.getString(13),new ArrayList<>()));
        // Fetch product snapshots in batches, even for an unpaginated annual report.
        for(int offset=0;offset<orders.size();offset+=500){
            var batch=orders.subList(offset,Math.min(orders.size(),offset+500));
            var lines=new HashMap<Long,List<Product>>();
            batch.forEach(o->lines.put(o.id(),o.items()));
            var products=com.example.mens_store.service.ReturnItems.summaries(db,lines.keySet());
            for(var o:batch)if(o.returnState()!=null)o.returnedItems().addAll(products.getOrDefault(o.id(),List.of()));
            String details="""
                SELECT l.don_hang_id,l.san_pham_id,l.ten_san_pham, /*RECEIPT_SIZE*/,l.so_luong,l.don_gia
                FROM chi_tiet_don_hang l
                WHERE l.don_hang_id IN (:orders) ORDER BY l.don_hang_id,l.chi_tiet_don_hang_id
                """;
            db.query(details,Map.of("orders",lines.keySet()),(org.springframework.jdbc.core.RowCallbackHandler)r->{
                String size=ref(r.getString(4));
                lines.get(r.getLong(1)).add(new Product(r.getInt(2),r.getString(3),
                        size.isEmpty()||"DEFAULT".equals(size)?"—":size,r.getLong(5),r.getLong(6)));
            });
        }
        String base=report.window().link(false,report.focus()==null?null:report.focus().index());
        String period=range.start().format(DATE)+" – "+range.stop().minusSeconds(1).format(DATE);
        var labels=new LinkedHashMap<String,String>();
        labels.put("ALL","Tất cả");labels.put("COD","Tiền mặt");
        labels.put("CHUYEN_KHOAN","Chuyển khoản");labels.put("RETURN","Trả hàng");
        var tabs=labels.entrySet().stream().map(e->{
            String key=e.getKey();
            var rows=orders.stream().filter(o->"ALL".equals(key)||key.equals(o.saleMethod())||
                    ("RETURN".equals(key)&&o.refundInPeriod())).toList();
            return new Total(key,e.getValue(),rows.size(),rows.stream().filter(Receipt::paid).count(),
                    rows.stream().mapToLong(Receipt::net).sum(),
                    rows.stream().filter(o->o.saleInPeriod()&&!o.paid()).mapToLong(Receipt::amount).sum());
        }).toList();
        String via=channel;
        var active=tabs.stream().filter(t->t.code().equals(via)).findFirst().orElseThrow();
        return new Ledger(base,period,basis,via,id>0?id:null,name,tabs,active,1,1,orders);
    }
}
