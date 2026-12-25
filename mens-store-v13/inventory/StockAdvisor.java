package com.example.mens_store.service;

import com.example.mens_store.dto.SalesWindow;
import com.example.mens_store.model.Product;
import com.example.mens_store.repository.ShopRepository;
import com.example.mens_store.service.MensSizeInventory.ProductRow;
import com.example.mens_store.service.MensSizeInventory.SizeRow;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
public class StockAdvisor {
    public static final int LIMIT=10;
    private final MensSizeInventory stock;
    private final ShopRepository shop;
    private final JdbcTemplate jdbc;

    public StockAdvisor(MensSizeInventory stock,ShopRepository shop,JdbcTemplate jdbc){
        this.stock=stock; this.shop=shop; this.jdbc=jdbc;
    }

    public record Variant(String code,String label,int quantity,Long forecast) {
        public boolean low(){return quantity<LIMIT;}
        public long gap(){return Math.max(0L,Math.max(LIMIT,forecast==null?0:forecast)-quantity);}
    }
    public record Entry(Product item,List<Variant> sizes,boolean managed,boolean mismatch,boolean fast) {
        public int lowCount(){return managed?(int)sizes.stream().filter(Variant::low).count():0;}
        public int outCount(){return managed?(int)sizes.stream().filter(v->v.quantity()==0).count():0;}
        public boolean alert(){return item.stock()<LIMIT || lowCount()>0;}
        public boolean totalLow(){return item.stock()<LIMIT;}
        public long gap(){return !managed?Math.max(0,LIMIT-item.stock()):sizes.stream().filter(Variant::low).mapToLong(Variant::gap).sum();}
        public int urgency(){
            if(item.stock()==0)return 0;
            if(totalLow())return 1;
            if(outCount()>0)return 2;
            return alert()?3:4;
        }
        public String status(){
            if(item.stock()==0)return "Hết hàng";
            if(totalLow())return "Sắp hết";
            if(lowCount()>0)return lowCount()+" size dưới "+LIMIT;
            return managed?"Đủ hàng":"Chưa chia size";
        }
    }
    public record Board(Page<Entry> result,String filter,int total,long alerts,long lowTotal,long empty,
                        long lowSizes,long unallocated) {}
    private record Key(int product,String size) {}

    // Fit a straight line through four complete 7-day sales buckets and predict week five.
    static Long forecast(long[] weeks){
        if(weeks==null || weeks.length!=4 || Arrays.stream(weeks).filter(v->v>0).count()<3)return null;
        double avg=Arrays.stream(weeks).average().orElse(0);
        double slope=0;
        for(int i=0;i<4;i++)slope+=(i-1.5)*(weeks[i]-avg);
        return Math.max(0,Math.round(avg+2.5*slope/5));
    }
    private Map<Key,long[]> sales(LocalDate end){
        LocalDate start=end.minusDays(28);
        Map<Key,long[]> result=new HashMap<>();
        jdbc.query("""
            SELECT ct.san_pham_id,ct.kich_co,DATE(d.thoi_gian_dat),SUM(ct.so_luong)
            FROM chi_tiet_don_hang ct JOIN don_hang d ON d.don_hang_id=ct.don_hang_id
            WHERE d.trang_thai='HOAN_TAT' AND d.trang_thai_thanh_toan='DA_THANH_TOAN'
              AND d.thoi_gian_dat>=? AND d.thoi_gian_dat<?
            GROUP BY ct.san_pham_id,ct.kich_co,DATE(d.thoi_gian_dat)
            """,(RowCallbackHandler)r->{
                var key=new Key(r.getInt(1),MensSizeInventory.normalize(r.getString(2)));
                int week=(int)ChronoUnit.DAYS.between(start,r.getDate(3).toLocalDate())/7;
                result.computeIfAbsent(key,k->new long[4])[week]+=r.getLong(4);
            },start.atStartOfDay(),end.atStartOfDay());
        return result;
    }
    // Use the same local K-means as the store's AI report. Rank using the entire active catalogue.
    private Set<String> fastSellers(List<Product> products, Map<Key,long[]> volumes){
        Map<Integer,Long> totals=new HashMap<>();
        volumes.forEach((k,days)->totals.merge(k.product(),Arrays.stream(days).sum(),Long::sum));
        var data=products.stream().filter(Product::active).map(p->new StoreIntelligence.Item(
                p.sku(),p.name(),p.stock(),totals.getOrDefault(p.id(),0L))).toList();
        var clusters=StoreIntelligence.fit(data);
        double average=data.stream().mapToLong(StoreIntelligence.Item::sold).average().orElse(0);
        Set<String> result=new HashSet<>();
        for(var group:clusters)if(group.sold()>average)
            for(var p:group.members())if(p.sold()>average)result.add(p.sku());
        return result;
    }

    static Entry entry(Product p,List<SizeRow> recorded,boolean fast,Map<String,Long> forecast){
        boolean managed=!recorded.isEmpty();
        var ref=new ProductRow(p.id(),p.sku(),p.name(),p.categoryId(),p.categoryName(),p.stock(),p.active(),p.image(),p.price(),"");
        var expected=MensSizeInventory.sizesFor(ref);
        var actual=new LinkedHashMap<String,Integer>();
        for(var v:recorded)actual.put(v.code(),v.quantity());
        boolean mismatch=managed && (!actual.keySet().equals(new HashSet<>(expected)) ||
                recorded.stream().mapToLong(SizeRow::quantity).sum()!=p.stock());
        var variants=new ArrayList<Variant>();
        for(var code:managed?actual.keySet():expected)
            variants.add(new Variant(code,"THEO_MAU".equals(code)?"Freesize":code,
                    actual.getOrDefault(code,0),forecast.get(code)));
        return new Entry(p,variants,managed,mismatch,fast);
    }
    static Board board(List<Entry> entries,String filter,String sort,int page,int size){
        var alerts=entries.stream().filter(Entry::alert).count();
        var low=entries.stream().filter(Entry::totalLow).count();
        var empty=entries.stream().filter(e->e.item().stock()==0).count();
        var unallocated=entries.stream().filter(e->!e.managed()).count();
        long sizes=entries.stream().mapToLong(Entry::lowCount).sum();
        Comparator<Entry> byId=Comparator.<Entry>comparingInt(e->e.item().id()).reversed();
        Comparator<Entry> order=switch(sort){
            case "moi" -> byId;
            case "gia-tang" -> Comparator.comparingLong(e->e.item().price());
            case "gia-giam" -> Comparator.<Entry>comparingLong(e->e.item().price()).reversed();
            case "ten" -> Comparator.comparing(e->e.item().name(),String.CASE_INSENSITIVE_ORDER);
            case "noi-bat" -> Comparator.<Entry,Boolean>comparing(e->e.item().featured()).reversed();
            default -> Comparator.comparingInt(Entry::urgency)
                    .thenComparing(e->!e.item().active()).thenComparing(e->!e.fast())
                    .thenComparing(Comparator.comparingLong(Entry::gap).reversed());
        };
        var rows=entries.stream().filter(e->switch(filter){
            case "alert" -> e.alert();
            case "total" -> e.totalLow();
            case "empty" -> e.item().stock()==0;
            case "sizes" -> e.lowCount()>0;
            case "unallocated" -> !e.managed();
            default -> true;
        }).sorted(order.thenComparing(byId)).toList();
        int index=Math.max(0,Math.min(page,(rows.size()-1)/size));
        int first=index*size;
        var result=new PageImpl<>(rows.subList(first,Math.min(first+size,rows.size())),PageRequest.of(index,size),rows.size());
        return new Board(result,filter,entries.size(),alerts,low,empty,sizes,unallocated);
    }
    public Board alerts(){return browse("",null,null,null,"priority","alert",0,4);}
    public Board browse(String q,Integer category,Long min,Long max,String sort,String scope,int page,int size){
        var products=shop.allAdmin();
        var sizes=stock.sizeOverview();
        var history=sales(LocalDate.now(SalesWindow.ZONE));
        var fast=fastSellers(products,history);
        String filter=Set.of("alert","total","empty","sizes","unallocated").contains(scope)?scope:"all";
        var entries=new ArrayList<Entry>();
        var estimates=new HashMap<Integer,Map<String,Long>>();
        history.forEach((key,values)->{
            var prediction=forecast(values);
            if(prediction!=null)estimates.computeIfAbsent(key.product(),k->new HashMap<>()).put(key.size(),prediction);
        });
        for(var product:ProductSearch.filter(products,q.substring(0,Math.min(q.length(),100)))){
            if((category!=null && category!=product.categoryId()) || (min!=null && product.price()<min)
                || (max!=null && product.price()>max))continue;
            entries.add(entry(product,sizes.getOrDefault(product.id(),List.of()),
                    fast.contains(product.sku()),estimates.getOrDefault(product.id(),Map.of())));
        }
        return board(entries,filter,sort,page,size);
    }
}
