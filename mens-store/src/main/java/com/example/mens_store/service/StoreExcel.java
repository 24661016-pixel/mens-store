package com.example.mens_store.service;

import com.example.mens_store.dto.SalesWindow;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.io.*;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Fill the five fixed sheets of the packaged Excel template. User data is always literal text or numeric. */
@Service
public class StoreExcel {
    private final JdbcTemplate db;
    private final PurchaseService purchases;
    private final RevenueService sales;
    public StoreExcel(JdbcTemplate db,PurchaseService purchases,RevenueService sales){
        this.db=db;this.purchases=purchases;this.sales=sales;
    }
    private static final Pattern SHEET=Pattern.compile("xl/worksheets/sheet([1-5])\\.xml");
    private static final Pattern CELL=Pattern.compile("<x:c r=\"([A-Z]+)(\\d+)\" s=\"(\\d+)\" t=\"\\w+\">(?:<x:f>(.*?)</x:f>)?(?:<x:v>.*?</x:v>)?</x:c>",Pattern.DOTALL);
    private static final Pattern REF=Pattern.compile("([A-Z]+)[78]\\b");
    private static final LocalDate ZERO=LocalDate.of(1899,12,30);
    private static BigDecimal ratio(long value,long divisor){
        return divisor==0?null:BigDecimal.valueOf(value).divide(BigDecimal.valueOf(divisor),12,RoundingMode.HALF_UP);
    }
    private static String xml(String s){
        StringBuilder clean=new StringBuilder();
        s.codePoints().filter(c->c==9||c==10||c==13||c>=32&&c<=0xd7ff||c>=0xe000&&c<=0xfffd||c>=0x10000&&c<=0x10ffff)
                .forEach(clean::appendCodePoint);
        return clean.toString().replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
    }
    private static String cell(String address,String style,String formula,Object raw){
        String tag="<x:c r=\""+address+"\" s=\""+style+"\"";
        String f=formula==null?"":"<x:f>"+formula+"</x:f>";
        if(raw==null)return formula==null?tag+"/>":tag+" t=\"str\">"+f+"</x:c>";
        if(raw instanceof LocalDate date)raw=ChronoUnit.DAYS.between(ZERO,date);
        if(raw instanceof LocalDateTime time)raw=ChronoUnit.DAYS.between(ZERO,time.toLocalDate())+time.toLocalTime().toSecondOfDay()/86400.0;
        if(raw instanceof Number)return tag+" t=\"n\">"+f+"<x:v>"+raw+"</x:v></x:c>";
        if(formula!=null)return tag+" t=\"str\">"+f+"<x:v>"+xml(raw.toString())+"</x:v></x:c>";
        return tag+" t=\"inlineStr\"><x:is><x:t xml:space=\"preserve\">"+xml(raw.toString())+"</x:t></x:is></x:c>";
    }
    private static String top(String source,String subtitle,Map<String,Object> totals,int end){
        return CELL.matcher(source).replaceAll(m->{
            String address=m.group(1)+m.group(2);
            if(address.equals("B3"))return Matcher.quoteReplacement(cell(address,m.group(3),null,subtitle));
            if(!totals.containsKey(address))return Matcher.quoteReplacement(m.group());
            String formula=m.group(4);
            if(formula!=null&&formula.startsWith("SUM("))formula=formula.replace(":"
                +m.group(1)+"8)",":"+m.group(1)+end+")");
            return Matcher.quoteReplacement(cell(address,m.group(3),formula,totals.get(address)));
        });
    }
    private record Column(String name,String style,String formula){}
    private static List<Column> columns(String prototype){
        var fields=new ArrayList<Column>();
        var cells=CELL.matcher(prototype);
        while(cells.find())fields.add(new Column(cells.group(1),cells.group(3),cells.group(4)));
        return fields;
    }
    private static void put(ZipOutputStream out,String text)throws IOException{
        out.write(text.getBytes(StandardCharsets.UTF_8));
    }
    static void fill(ZipOutputStream out,String source,String subtitle,Map<String,Object> totals,List<Object[]> rows)throws IOException{
        if(rows.size()>1_048_570)throw new IllegalArgumentException("Quá nhiều dòng cho Excel. Hãy chọn kỳ ngắn hơn.");
        int a=source.indexOf("<x:row r=\"7\""),b=source.indexOf("<x:row r=\"8\""),c=source.indexOf("</x:sheetData>");
        var odd=columns(source.substring(a,b)); var even=columns(source.substring(b,c));
        int end=Math.max(7,6+rows.size());
        put(out,top(source.substring(0,a),subtitle,totals,end));
        for(int i=0;i<rows.size();i++){
            int n=i+7;
            Object[] values=rows.get(i);
            List<Column> fields=i%2==0?odd:even;
            if(values.length!=fields.size())throw new IllegalStateException("Mẫu Excel không đúng phiên bản.");
            int height=31;
            for(Object v:values)if(v instanceof String txt && txt.length()>38)height=Math.min(220,Math.max(height,16*(1+txt.length()/18)));
            StringBuilder row=new StringBuilder("<x:row r=\""+n+"\" ht=\""+height+"\" customHeight=\"1\">");
            for(int j=0;j<fields.size();j++){
                Column col=fields.get(j);
                String f=col.formula()==null?null:REF.matcher(col.formula()).replaceAll(m->m.group(1)+n);
                row.append(cell(col.name()+n,col.style(),f,values[j]));
            }
            put(out,row.append("</x:row>").toString());
        }
        put(out,"</x:sheetData><x:autoFilter ref=\"B6:"+odd.get(odd.size()-1).name()+end+"\"/></x:worksheet>");
    }
    static Map<String,Object> figures(String cols,long... totals){
        var result=new HashMap<String,Object>();
        for(int i=0;i<cols.length();i++)result.put(cols.charAt(i)+"5",totals[i]);
        return result;
    }
    @Transactional(readOnly=true)
    public byte[] export(SalesWindow window)throws IOException{
        var log=purchases.history(window);
        var report=sales.load(window,null);
        Map<String,Object> summary=new HashMap<>();
        Object[] left={report.units(),report.money(),report.pending(),report.cash(),report.wire(),report.returned(),report.net()};
        Object[] right={log.units(),log.base(),log.tax(),log.cost(),log.retail(),ratio(log.profit(),log.retail()),log.profit()};
        for(int i=0;i<7;i++){
            summary.put("D"+(i+6),left[i]);summary.put("H"+(i+6),right[i]);
        }
        String period=window.label()+"    /    VND    /    mens-store";
        var bytes=new ByteArrayOutputStream();
        try(var in=new ZipInputStream(new ClassPathResource("reports/store.xlsx").getInputStream());
            var out=new ZipOutputStream(bytes)){
            int sheets=0;
            for(ZipEntry e;(e=in.getNextEntry())!=null;){
                out.putNextEntry(new ZipEntry(e.getName()));
                var match=SHEET.matcher(e.getName());
                if(!match.matches()){in.transferTo(out);out.closeEntry();continue;}
                sheets++;
                String template=new String(in.readAllBytes(),StandardCharsets.UTF_8);
                var rows=new ArrayList<Object[]>();
                switch(Integer.parseInt(match.group(1))){
                    case 1 -> put(out,top(template,period,summary,0));
                    case 2 -> {
                        for(var l:log.lines()){
                            var a=l.calc();
                            rows.add(new Object[]{l.date(),l.code(),l.supplier(),l.invoice(),l.sku(),l.name(),l.label(),l.qty(),l.base(),
                                l.rate().movePointLeft(2),a.tax(),a.cost(),l.sale(),a.profit(),ratio(a.profit(),l.sale()),a.baseTotal(),
                                a.taxTotal(),a.costTotal(),a.saleTotal(),a.profitTotal(),l.repriced()?"Có":"Không",l.note()});
                        }
                        fill(out,template,period+"    /    Lãi dự kiến theo giá ghi trên phiếu",
                            figures("IQRSTU",log.units(),log.base(),log.tax(),log.cost(),log.retail(),log.profit()),rows);
                    }
                    case 3 -> {
                        for(var b:report.rows())rows.add(new Object[]{b.label(),b.cash(),b.wire(),b.returned(),b.net(),b.units(),b.money(),b.money()-b.cash()-b.wire()});
                        fill(out,template,period+"    /    Chi tiết theo "+window.unit(),figures("CDEFGHI",report.cash(),report.wire(),
                            report.returned(),report.net(),report.units(),report.money(),report.pending()),rows);
                    }
                    case 4 -> {
                        for(var p:report.products())for(var v:p.variants())rows.add(new Object[]{p.sku(),p.name(),v.size(),v.units(),v.money(),ratio(v.money(),v.units())});
                        fill(out,template,period+"    /    Giá trị đơn đã giao trước hoàn tiền",figures("EF",report.units(),report.money()),rows);
                    }
                    case 5 -> {
                        rows.addAll(transactions(window));
                        fill(out,template,period+"    /    Ngày đặt đơn hoặc ngày hoàn tiền",figures("H",report.net()),rows);
                    }
                }
                out.closeEntry();
            }
            if(sheets!=5)throw new IOException("Thiếu trang báo cáo Excel.");
        }
        return bytes.toByteArray();
    }
    private List<Object[]> transactions(SalesWindow w){
        var start=w.from().atStartOfDay();var stop=w.to().plusDays(1).atStartOfDay();
        return db.query("""
            SELECT thoi_gian_dat stamp,ma_don_hang code,0 is_return,phuong_thuc_thanh_toan='COD' is_cash,
                   trang_thai_thanh_toan='DA_THANH_TOAN' confirmed,tong_tien amount
            FROM don_hang WHERE trang_thai='HOAN_TAT' AND thoi_gian_dat>=? AND thoi_gian_dat<?
            UNION ALL
            SELECT f.refunded_at,d.ma_don_hang,1,f.method='CASH',1,f.amount FROM ms_order_refunds f
            JOIN don_hang d ON d.don_hang_id=f.order_id WHERE f.refunded_at>=? AND f.refunded_at<?
            ORDER BY stamp,code
            """,(r,i)->{
                boolean refund=r.getBoolean(3),paid=r.getBoolean(5);
                long amount=r.getLong(6);
                return new Object[]{r.getObject(1,LocalDateTime.class),r.getString(2),refund?"Hoàn tiền":"Đơn đã giao",
                    r.getBoolean(4)?"Tiền mặt":"Chuyển khoản",
                    refund?"Đã hoàn":paid?"Đã thu":"Chưa xác nhận",amount,refund?-amount:paid?amount:0L};
            },start,stop,start,stop);
    }
}
