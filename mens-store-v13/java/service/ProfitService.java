package com.example.mens_store.service;

import com.example.mens_store.dto.SalesWindow;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.io.*;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Read-only estimate. Sold units use a receipt on/before the order date, never a later purchase. */
@Service
public class ProfitService {
    private final JdbcTemplate db;
    private final RevenueService revenue;
    public ProfitService(JdbcTemplate db,RevenueService revenue){this.db=db;this.revenue=revenue;}
    private static final DateTimeFormatter DAY=DateTimeFormatter.ofPattern("dd/MM/yyyy");
    public static final LocalDate EXAMPLE=LocalDate.of(2026,12,24);
    public record Cost(LocalDate date,long base,BigDecimal rate,long tax) {
        static Cost of(LocalDate d,long base,BigDecimal rate){
            var input=new PurchaseService.Input(1,"ALL",1,base,rate,1);
            return new Cost(d,base,rate,PurchaseService.calculate(input).tax());
        }
        public long full(){return Math.addExact(base,tax);}
        public String day(){return date.format(DAY);}
    }
    public record Sale(LocalDate date,String sku,String name,String size,long units,Cost cost,
                       long revenue,Integer off,String payment){
        public String day(){return date.format(DAY);}
        public Long price(){return units<1?null:BigDecimal.valueOf(revenue).divide(BigDecimal.valueOf(units),0,RoundingMode.HALF_UP).longValueExact();}
        public Long unitProfit(){return cost==null||units<1?null:price()-cost.full();}
        public Long profit(){return unitProfit()==null?null:Math.subtractExact(revenue,Math.multiplyExact(cost.full(),units));}
    }
    public record Item(String sku,String name,long retail,Cost cost,long units,long revenue,Long profit){
        public long price(int pct){return Math.addExact(Math.multiplyExact(retail,100L-pct),50L)/100L;}
        public Long gain(int pct){return cost==null?null:price(pct)-cost.full();}
        public String status(){return cost==null?"Thiếu giá vốn":gain(30)>0?"Có lãi":gain(30)==0?"Hòa vốn":"Lỗ";}
    }
    public record Report(SalesWindow period,boolean demo,List<Item> items,List<Sale> lines,long units,
                         long revenue,long profit,int missing,long returns,int safe,int checked) {
        public String title(){return demo?"Dữ liệu mẫu":"Cửa hàng";}
        public String excel(){
            return period.link(false,null).replace("/quan-tri/doanh-thu?","/quan-tri/bao-cao/loi-nhuan.xlsx?")+
                (demo?"&source=sample":"");
        }
        public String note(){return title()+"   /   "+period.label()+"   /   VND   /   Lãi gộp trước hoàn tiền và chi phí khác"+
            (missing>0?". Chỉ cộng lãi các dòng đủ giá vốn.":"");}
    }
    private record Product(String sku,String name,long price,Cost cost){}
    private static final class Sum {
        long units,money,profit;
        boolean anyKnown=false;
        void add(Sale s){
            units=Math.addExact(units,s.units());
            money=Math.addExact(money,s.revenue());
            if(s.profit()!=null){anyKnown=true;profit=Math.addExact(profit,s.profit());}
        }
    }
    private static Report collect(SalesWindow w,boolean demo,Map<String,Product> products,List<Sale> lines,long returns){
        lines.sort(Comparator.comparing(Sale::date).thenComparing(Sale::sku));
        var sums=new HashMap<String,Sum>();var total=new Sum();int missing=0;
        for(var s:lines){
            total.add(s);sums.computeIfAbsent(s.sku(),k->new Sum()).add(s);
            if(s.profit()==null)missing++;
        }
        var items=new ArrayList<Item>();int checked=0,safe=0;
        for(Product p:products.values()){
            Sum t=sums.getOrDefault(p.sku(),new Sum());
            Item item=new Item(p.sku(),p.name(),p.price(),p.cost(),t.units,t.money,t.anyKnown||t.units==0?t.profit:null);
            if(item.cost()!=null){checked++;if(item.gain(30)>0)safe++;}
            items.add(item);
        }
        return new Report(w,demo,items,lines,total.units,total.money,total.profit,missing,returns,safe,checked);
    }
    /** Static demonstration, isolated from all purchase, product and order tables. */
    public static Report sample(SalesWindow w){
        var items=new TreeMap<String,Product>();var lines=new ArrayList<Sale>();
        try(var file=new ClassPathResource("reports/profit-sample.tsv").getInputStream();
            var reader=new BufferedReader(new InputStreamReader(file,StandardCharsets.UTF_8))){
            reader.readLine();int i=0;
            for(String line;(line=reader.readLine())!=null;i++){
                String[] f=line.split("\t");
                var cost=Cost.of(EXAMPLE.withDayOfMonth(1),Long.parseLong(f[3]),new BigDecimal(f[4]));
                var sku=f[0];var name=f[1];long retail=Long.parseLong(f[2]);
                var item=new Item(sku,name,retail,cost,0,0,0L);
                items.put(sku,new Product(sku,name,retail,cost));
                String size=i<10?"M":i<14?"32":i<17?"L":"Freesize";
                for(int j=0;j<3;j++){
                    int pct=20+j*5;
                    LocalDate day=EXAMPLE.withDayOfMonth(1+8*j+(i*3+2*j)%8);
                    if(day.isBefore(w.from())||day.isAfter(w.to()))continue;
                    long qty=Long.parseLong(f[6+j]);
                    lines.add(new Sale(day,sku,name,size,qty,cost,qty*item.price(pct),pct,(i+j)%3==0?"Tiền mặt":"Chuyển khoản"));
                }
            }
        }catch(IOException ex){throw new UncheckedIOException(ex);}
        return collect(w,true,items,lines,0);
    }

    static final class Timeline {
        private final Map<String,NavigableMap<LocalDate,Cost>> prices=new HashMap<>();
        void add(String size,Cost cost){prices.computeIfAbsent(size,k->new TreeMap<>()).put(cost.date(),cost);}
        private Cost get(String key,LocalDate d){
            var history=prices.get(key);var e=history==null?null:history.floorEntry(d);
            return e==null?null:e.getValue();
        }
        Cost forSale(String size,LocalDate d){
            Cost matched=get(size,d),general=get("ALL",d);
            if(matched==null)return general;
            return general!=null&&general.date().isAfter(matched.date())?general:matched;
        }
        Cost conservative(LocalDate d){
            return prices.keySet().stream().filter(k->!"ALL".equals(k)).map(k->forSale(k,d))
                .filter(Objects::nonNull).max(Comparator.comparingLong(Cost::full)).orElse(get("ALL",d));
        }
    }
    @Transactional(readOnly=true)
    public Report live(SalesWindow period){
        var prices=new HashMap<Integer,Timeline>();
        db.query("""
            SELECT l.product_id,l.size_code,h.purchased_on,l.unit_base,l.tax_rate
              FROM ms_purchases h JOIN ms_purchase_items l ON l.purchase_id=h.id
             WHERE h.purchased_on<=? ORDER BY h.purchased_on,h.id,l.id
            """,(RowCallbackHandler)r->prices.computeIfAbsent(r.getInt(1),k->new Timeline())
                .add(r.getString(2),Cost.of(r.getObject(3,LocalDate.class),r.getLong(4),r.getBigDecimal(5))),period.to());
        var products=new TreeMap<String,Product>();var lines=new ArrayList<Sale>();
        db.query("SELECT san_pham_id,ma_san_pham,ten_san_pham,gia_ban,trang_thai FROM san_pham",
            (RowCallbackHandler)r->{
                int id=r.getInt(1);String sku=r.getString(2);
                Cost cost=prices.containsKey(id)?prices.get(id).conservative(period.to()):null;
                if(r.getBoolean(5))products.put(sku,new Product(sku,r.getString(3),r.getLong(4),cost));
            });
        var report=revenue.loadWithLines(period,null,(line,share)->{
            if(!line.confirmed()||!("COD".equals(line.method())||"CHUYEN_KHOAN".equals(line.method())))return;
            String sku=Objects.toString(line.sku(),"SP-"+line.productId());
            String name=Objects.toString(line.name(),"Thiếu chi tiết đơn");
            String size=Objects.toString(line.size(),"").strip();
            if(size.isEmpty()||"DEFAULT".equals(size))size="THEO_MAU";
            LocalDate date=line.placed().toLocalDate();
            Timeline history=prices.get(line.productId());
            Cost cost=history==null?null:history.forSale(size,date);
            products.putIfAbsent(sku,new Product(sku,name,0,null));
            lines.add(new Sale(date,sku,name,size.equals("THEO_MAU")?"Theo mẫu":size,line.units(),cost,share,null,
                "COD".equals(line.method())?"Tiền mặt":"Chuyển khoản"));
        });
        return collect(period,false,products,lines,report.returned());
    }
}
