package com.example.mens_store.service;

import org.springframework.core.io.ClassPathResource;
import com.example.mens_store.service.ProfitService.*;
import java.util.*;
import java.util.zip.*;
import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/** Two-sheet, formula-based report. All product strings are written as literal text. */
public final class ProfitExcel {
    private ProfitExcel(){}
    public static byte[] build(Report report)throws IOException{
        var summary=new ArrayList<Object[]>();
        var sales=new ArrayList<Object[]>();
        for(Item p:report.items()){
            Cost c=p.cost();
            summary.add(new Object[]{p.sku(),p.name(),p.units(),p.revenue(),p.profit(),
                c==null?null:c.base(),c==null?null:c.tax(),p.retail(),
                p.price(20),p.gain(20),p.price(25),p.gain(25),p.price(30),p.gain(30),p.status(),c==null?null:c.date()});
        }
        for(Sale s:report.lines()){
            Cost c=s.cost();
            sales.add(new Object[]{s.date(),s.name(),s.sku(),s.size(),s.units(),
                c==null?null:c.base(),c==null?null:c.tax(),s.price(),s.unitProfit(),s.revenue(),s.profit(),
                s.off()==null?null:BigDecimal.valueOf(s.off(),2),c==null?null:c.date(),s.payment(),
                c==null?null:c.rate().movePointLeft(2)});
        }
        var bytes=new ByteArrayOutputStream();
        try(var in=new ZipInputStream(new ClassPathResource("reports/profit.xlsx").getInputStream());
            var out=new ZipOutputStream(bytes)){
            int sheets=0;
            for(ZipEntry e;(e=in.getNextEntry())!=null;){
                out.putNextEntry(new ZipEntry(e.getName()));
                boolean first=e.getName().equals("xl/worksheets/sheet1.xml");
                if(first||e.getName().equals("xl/worksheets/sheet2.xml")){
                    var totals=StoreExcel.figures(first?"DEF":"FKL",report.units(),report.revenue(),report.profit());
                    StoreExcel.fill(out,new String(in.readAllBytes(),StandardCharsets.UTF_8),report.note(),totals,first?summary:sales);
                    sheets++;
                }else in.transferTo(out);
                out.closeEntry();
            }
            if(sheets!=2)throw new IOException("Mẫu báo cáo lãi không hợp lệ.");
        }
        return bytes.toByteArray();
    }
}
