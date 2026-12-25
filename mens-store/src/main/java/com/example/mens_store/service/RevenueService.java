package com.example.mens_store.service;

import com.example.mens_store.dto.SalesWindow;
import com.example.mens_store.repository.RevenueRepository;
import com.example.mens_store.repository.RevenueRepository.Line;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class RevenueService {
    private final RevenueRepository sales;
    public RevenueService(RevenueRepository sales){this.sales=sales;}
    public record Bucket(int index,String label,String shortLabel,long money,long units,long cash,long wire,long returned){
        public long net(){return Math.subtractExact(Math.addExact(cash,wire),returned);}
    }
    public record Variant(String size,long money,long units){}
    public record Item(int id,String sku,String name,long money,long units,List<Variant> variants){}
    public record Report(SalesWindow window,List<Bucket> rows,List<Item> products,long money,long units,
                         Bucket focus,long detailMoney,long detailUnits,boolean incomplete){
        public long cash(){return rows.stream().mapToLong(Bucket::cash).reduce(0,Math::addExact);}
        public long wire(){return rows.stream().mapToLong(Bucket::wire).reduce(0,Math::addExact);}
        public long returned(){return rows.stream().mapToLong(Bucket::returned).reduce(0,Math::addExact);}
        public long net(){return Math.subtractExact(Math.addExact(cash(),wire()),returned());}
        public long pending(){return money-cash()-wire();}
        public String channel(String code){return window.link(false,null)+"&via="+code+"#receipts";}
    }
    private static class Totals {
        long money,units,cash,wire,returned;
        void add(long amount,long qty){
            money=Math.addExact(money,amount);
            units=Math.addExact(units,qty);
        }
    }
    private static final class Article extends Totals {
        final String sku,name;
        final Map<String,Totals> sizes=new TreeMap<>();
        Article(Line l){
            this.sku=Objects.toString(l.sku(),"—");
            this.name=Objects.toString(l.name(),"Thiếu dòng chi tiết");
        }
        Item view(int id){
            var variants=sizes.entrySet().stream().map(e->new Variant(e.getKey(),e.getValue().money,e.getValue().units)).toList();
            return new Item(id,sku,name,money,units,variants);
        }
    }
    private static LocalDateTime floor(LocalDateTime d,String group){
        return switch(group){
            case "hour" -> d.withMinute(0).withSecond(0).withNano(0);
            case "day" -> d.toLocalDate().atStartOfDay();
            case "month" -> d.toLocalDate().withDayOfMonth(1).atStartOfDay();
            default -> d.toLocalDate().withDayOfYear(1).atStartOfDay();
        };
    }
    private static LocalDateTime next(LocalDateTime d,String group){
        return switch(group){case "hour" -> d.plusHours(1); case "day" -> d.plusDays(1);
            case "month" -> d.plusMonths(1); default -> d.plusYears(1);};
    }
    private static String format(LocalDateTime d,String group,boolean compact){
        String pattern=switch(group){
            case "hour" -> "HH:mm"; case "day" -> compact?"dd/MM":"dd/MM/yyyy";
            case "month" -> "MM/yyyy"; default -> "yyyy";
        };
        return d.format(DateTimeFormatter.ofPattern(pattern));
    }
    @Transactional(readOnly=true)
    public Report load(SalesWindow window,Integer focusIndex){
        return loadWithLines(window,focusIndex,null);
    }
    @Transactional(readOnly=true)
    public Report loadWithLines(SalesWindow window,Integer focusIndex,java.util.function.BiConsumer<Line,Long> allocatedLine){
        String group=window.group();
        LocalDateTime start=window.from().atStartOfDay(), stop=window.to().plusDays(1).atStartOfDay();
        var slots=new LinkedHashMap<LocalDateTime,Totals>();
        for(var t=floor(start,group);t.isBefore(stop);t=next(t,group))slots.put(t,new Totals());
        if(focusIndex!=null && (focusIndex<0 || focusIndex>=slots.size()))
            throw new IllegalArgumentException("Mốc thời gian không nằm trong báo cáo.");
        var selected=focusIndex==null?null:new ArrayList<>(slots.keySet()).get(focusIndex);
        var articles=new LinkedHashMap<Integer,Article>();
        Totals total=new Totals();
        class Ledger {
            final List<Line> order=new ArrayList<>();
            boolean incomplete;
            void append(Line line){
                if(!order.isEmpty() && line.orderId()!=order.get(0).orderId()) flush();
                order.add(line);
            }
            void flush(){
                if(order.isEmpty()) return;
                var first=order.get(0);
                long gross=0,qty=0;
                for(var line:order){
                    gross=Math.addExact(gross,line.gross());
                    qty=Math.addExact(qty,line.units());
                }
                var stamp=floor(first.placed(),group);
                Totals slot=slots.get(stamp);
                slot.add(first.paid(),qty);
                if(first.confirmed()){
                    if("COD".equals(first.method()))slot.cash=Math.addExact(slot.cash,first.paid());
                    if("CHUYEN_KHOAN".equals(first.method()))slot.wire=Math.addExact(slot.wire,first.paid());
                }
                total.add(first.paid(),qty);
                if(first.productId()==0) incomplete=true;
                if(selected==null || stamp.equals(selected)){
                    // Allocate order discounts and delivery fees proportionally. Round cumulative shares
                    // in VND, then take differences so the allocation never gains or loses one dong.
                    long cumulative=0,allocated=0;
                    for(var line:order){
                        cumulative=Math.addExact(cumulative,line.gross());
                        long through=gross==0 ? first.paid() : BigDecimal.valueOf(first.paid())
                            .multiply(BigDecimal.valueOf(cumulative)).divide(BigDecimal.valueOf(gross),0,RoundingMode.HALF_UP).longValueExact();
                        long share=through-allocated;
                        allocated=through;
                        if(allocatedLine!=null)allocatedLine.accept(line,share);
                        var article=articles.computeIfAbsent(line.productId(),id->new Article(line));
                        article.add(share,line.units());
                        String size=line.size()==null||line.size().isBlank()||"DEFAULT".equals(line.size())?"Theo mẫu":line.size();
                        article.sizes.computeIfAbsent(size,key->new Totals()).add(share,line.units());
                    }
                }
                order.clear();
            }
        }
        Ledger ledger=new Ledger();
        sales.read(start,stop,ledger::append);
        ledger.flush();
        // Return amounts are booked on the actual refund date, independently of sale date.
        sales.refunds(start,stop,refund->{
            Totals slot=slots.get(floor(refund.refundedAt(),group));
            slot.returned=Math.addExact(slot.returned,refund.amount());
        });
        var rows=new ArrayList<Bucket>();
        slots.forEach((when,v)->rows.add(new Bucket(rows.size(),format(when,group,false),
            format(when,group,true),v.money,v.units,v.cash,v.wire,v.returned)));
        var products=articles.entrySet().stream().map(e->e.getValue().view(e.getKey()))
            .sorted(Comparator.comparingLong(Item::money).reversed().thenComparing(Item::sku)).toList();
        var focus=focusIndex==null?null:rows.get(focusIndex);
        return new Report(window,rows,products,total.money,total.units,focus,focus==null?total.money:focus.money(),
            focus==null?total.units:focus.units(),ledger.incomplete);
    }
    private static String cell(String raw){
        String s=Objects.toString(raw,"").replaceAll("[\\p{Cntrl}]"," ").strip();
        if(!s.isEmpty() && "=+-@".indexOf(s.charAt(0))>=0) s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
    public byte[] export(Report r){
        var text=new StringBuilder("\ufeff");
        text.append("Khoảng báo cáo,").append(cell(r.window().label())).append("\r\n");
        text.append("Kỳ,Doanh thu thuần (VND),Số lượng bán,Tiền mặt,Chuyển khoản,Đã hoàn trả,Giá trị đơn hoàn tất\r\n");
        for(var b:r.rows()) text.append(cell(b.label())).append(',').append(b.net()).append(',').append(b.units())
            .append(',').append(b.cash()).append(',').append(b.wire()).append(',').append(b.returned()).append(',').append(b.money()).append("\r\n");
        text.append("Tổng kỳ,").append(r.net()).append(',').append(r.units())
            .append(',').append(r.cash()).append(',').append(r.wire()).append(',').append(r.returned()).append(',').append(r.money()).append("\r\n\r\n");
        text.append("Chi tiết,").append(cell(r.focus()==null?r.window().label():r.focus().label())).append("\r\n");
        text.append("Mã sản phẩm,Tên sản phẩm,Size,Giá trị đơn trước hoàn (VND),Số lượng bán\r\n");
        for(var p:r.products()) for(var v:p.variants()) text.append(cell(p.sku())).append(',').append(cell(p.name()))
            .append(',').append(cell(v.size())).append(',').append(v.money()).append(',').append(v.units()).append("\r\n");
        text.append("Tổng chi tiết,,,").append(r.detailMoney()).append(',').append(r.detailUnits()).append("\r\n");
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }
}
