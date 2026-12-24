package com.example.mens_store.service;

import com.example.mens_store.dto.SalesWindow;
import com.example.mens_store.repository.RevenueRepository;
import com.example.mens_store.repository.ReceiptRepository;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;

class RevenueServiceTest {
    LocalDate day=LocalDate.of(2024,2,29);
    SalesWindow filter(String... pairs){
        var q=new HashMap<String,String>();
        for(int i=0;i<pairs.length;i+=2) q.put(pairs[i],pairs[i+1]);
        return SalesWindow.parse(q,day);
    }
    RevenueService service=new RevenueService(new RevenueRepository(null){
        @Override public void read(LocalDateTime start,LocalDateTime stop,Consumer<Line> out){
            var time=day.atTime(23,59,59);
            if(!time.isBefore(start)&&time.isBefore(stop)){
                out.accept(new Line(1,time,100,1,"T1","Tee","M",1,40));
                out.accept(new Line(1,time,100,1,"T1","Tee","L",1,40));
                out.accept(new Line(1,time,100,2,"S1","Shirt","M",1,40));
                out.accept(new Line(2,time,70,2,"S1","Shirt","M",2,70));
            }
        }
    });
    @Test void receiptRangeMatchesSelectedBucket(){
        var hour=ReceiptRepository.interval(service.load(filter("type","day"),23));
        assertEquals(day.atTime(23,0),hour.start());
        assertEquals(day.plusDays(1).atStartOfDay(),hour.stop());
        var first=ReceiptRepository.interval(service.load(filter("type","custom","from","2023-12-31","to","2024-02-29","group","year"),0));
        assertEquals(LocalDate.of(2023,12,31).atStartOfDay(),first.start());
        assertEquals(LocalDate.of(2024,1,1).atStartOfDay(),first.stop());
        var last=ReceiptRepository.interval(service.load(filter("type","custom","from","2024-01-15","to","2024-02-08","group","month"),1));
        assertEquals(LocalDate.of(2024,2,1).atStartOfDay(),last.start());
        assertEquals(LocalDate.of(2024,2,9).atStartOfDay(),last.stop());
    }
    @Test void receiptsKeepPaymentAndProductWhilePaging(){
        var t=new ReceiptRepository.Total("COD","Tiền mặt",12,10,1000,200);
        assertEquals(2,t.outstanding());
        var r=new ReceiptRepository.Ledger("/report?type=month","", "delivered","COD",5,"Tee",List.of(t),t,1,2,List.of());
        assertEquals("/report?type=month&via=COD&basis=delivered&item=5&sheet=2#receipts",r.go(2));
        assertEquals("/report?type=month&via=CHUYEN_KHOAN&basis=delivered&item=5&sheet=1#receipts",r.tab("CHUYEN_KHOAN"));
        assertFalse(r.clear().contains("item="));
    }
    @Test void dayAndHour(){
        var r=service.load(filter("type","day"),23);
        assertEquals(24,r.rows().size()); assertEquals(170,r.detailMoney());assertEquals(5,r.detailUnits());
        assertEquals(0,r.rows().get(22).units());
    }
    @Test void leapMonthAndAllocation(){
        var r=service.load(filter("type","month","month","2024-02"),null);
        assertEquals(29,r.rows().size());assertEquals(170,r.money());
        assertEquals(170,r.products().stream().mapToLong(RevenueService.Item::money).sum());
        assertEquals(5,r.products().stream().mapToLong(RevenueService.Item::units).sum());
        assertEquals(2,r.products().stream().filter(p->p.id()==1).findFirst().orElseThrow().variants().size());
    }
    @Test void exactYear(){
        var r=service.load(filter("type","year","year","2024"),1);
        assertEquals(12,r.rows().size());assertEquals(170,r.focus().money());
    }
    @Test void inclusiveCrossYear(){
        var r=service.load(filter("type","custom","from","2023-12-31","to","2024-02-29","group","year"),0);
        assertEquals(2,r.rows().size());assertEquals(170,r.money());assertEquals(0,r.detailUnits());assertTrue(r.products().isEmpty());
    }
    @Test void invalidDatesAndSelection(){
        assertThrows(IllegalArgumentException.class,()->filter("type","day","day","2023-02-29"));
        assertThrows(IllegalArgumentException.class,()->filter("type","custom","from","2024-04-01","to","2024-03-01"));
        assertThrows(IllegalArgumentException.class,()->service.load(filter("type","year"),12));
    }
    @Test void csvAndNoData(){
        var r=service.load(filter("type","day","day","2024-03-01"),null);
        assertEquals(0,r.money()); assertTrue(r.products().isEmpty());
        assertTrue(new String(service.export(r),java.nio.charset.StandardCharsets.UTF_8).contains("Tổng kỳ,0,0"));
    }
}
