package com.example.mens_store.service;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import java.math.*;
import java.time.*;
import java.util.*;
import java.io.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;
import com.example.mens_store.dto.SalesWindow;

class ProfitServiceTest {
    @Test void fullMonthHasAllDiscountsAndTotals(){
        var r=ProfitService.sample(SalesWindow.parse(Map.of(),ProfitService.EXAMPLE));
        assertEquals(20,r.items().size());assertEquals(20,r.safe());assertEquals(60,r.lines().size());
        assertEquals(436,r.units());assertEquals(97435050,r.revenue());assertEquals(30410250,r.profit());
        assertEquals(37780,r.items().stream().mapToLong(i->i.gain(30)).min().orElseThrow());
        for(var p:r.items()){
            assertEquals(3,r.lines().stream().filter(l->l.sku().equals(p.sku())).count());
            assertTrue(p.gain(20)>p.gain(25)&&p.gain(25)>p.gain(30)&&p.gain(30)>0);
        }
    }
    @Test void priceBySizeAndDate(){
        var prices=new ProfitService.Timeline();
        var day=ProfitService.EXAMPLE;
        var early=ProfitService.Cost.of(day,100000,BigDecimal.valueOf(8));
        var late=ProfitService.Cost.of(day.plusDays(1),140000,BigDecimal.valueOf(10));
        prices.add("ALL",early);prices.add("M",late);
        assertNull(prices.forSale("M",day.minusDays(1)));
        assertEquals(early,prices.forSale("M",day));assertEquals(late,prices.forSale("M",day.plusDays(1)));
        assertEquals(early,prices.forSale("L",day.plusDays(3)));
        assertEquals(late,prices.conservative(day.plusDays(1)));
        assertEquals("Lỗ",new ProfitService.Item("P","P",200000,late,1,0,0L).status());
    }
    @Test void exportPreservesTotalsAndFormulas()throws Exception{
        var r=ProfitService.sample(SalesWindow.parse(Map.of("type","year","year","2026"),ProfitService.EXAMPLE));
        try(var z=new ZipInputStream(new ByteArrayInputStream(ProfitExcel.build(r)))){
            int sheets=0;
            for(ZipEntry e;(e=z.getNextEntry())!=null;){
                if(!e.getName().startsWith("xl/worksheets/sheet"))continue;
                String x=new String(z.readAllBytes(),StandardCharsets.UTF_8);
                assertTrue(x.contains("30410250"));assertTrue(x.contains("97435050"));
                assertTrue(x.contains("Dữ liệu mẫu"));assertFalse(x.contains("#REF!"));
                assertTrue(x.contains("SUM(F7:F66)")||x.contains("SUM(F7:F26)"));sheets++;
            }
            assertEquals(2,sheets);
        }
    }
}
