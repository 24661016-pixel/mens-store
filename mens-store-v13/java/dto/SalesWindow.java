package com.example.mens_store.dto;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.web.util.UriComponentsBuilder;

public record SalesWindow(String type, LocalDate from, LocalDate to, String group) {
    public static final ZoneId ZONE=ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd/MM/yyyy");
    public static SalesWindow parse(Map<String,String> values, LocalDate today){
        String type=values.getOrDefault("type","month");
        LocalDate start,end;
        try {
            switch(type) {
                case "day" -> start=end=LocalDate.parse(values.getOrDefault("day",today.toString()));
                case "month" -> {
                    var month=YearMonth.parse(values.getOrDefault("month",YearMonth.from(today).toString()));
                    start=month.atDay(1); end=month.atEndOfMonth();
                }
                case "year" -> {
                    var year=Year.parse(values.getOrDefault("year",String.valueOf(today.getYear())));
                    start=year.atDay(1); end=year.atMonth(12).atEndOfMonth();
                }
                case "custom" -> {
                    start=LocalDate.parse(values.getOrDefault("from",""));
                    end=LocalDate.parse(values.getOrDefault("to",""));
                }
                default -> throw new IllegalArgumentException("Chọn ngày, tháng, năm hoặc khoảng ngày.");
            }
        } catch(DateTimeException e){ throw new IllegalArgumentException("Vui lòng nhập đủ ngày, tháng hoặc năm hợp lệ."); }
        if(end.isBefore(start)) throw new IllegalArgumentException("Ngày kết thúc phải bằng hoặc sau ngày bắt đầu.");
        if(start.getYear()<2000 || end.getYear()>2100) throw new IllegalArgumentException("Chọn năm từ 2000 đến 2100.");
        String group=values.getOrDefault("group","auto");
        long days=ChronoUnit.DAYS.between(start,end)+1;
        if(group.equals("auto") || group.isBlank()){
            group=days==1?"hour":days<=62?"day":days<=731?"month":"year";
        }
        if(!Set.of("hour","day","month","year").contains(group) || ("hour".equals(group) && days!=1))
            throw new IllegalArgumentException("Cách nhóm không phù hợp với khoảng ngày.");
        if(days>3661 && "day".equals(group))
            throw new IllegalArgumentException("Khoảng trên 10 năm cần nhóm theo tháng hoặc năm.");
        return new SalesWindow(type,start,end,group);
    }
    public String label(){
        return from.equals(to)?from.format(DATE):from.format(DATE)+" – "+to.format(DATE);
    }
    public String unit(){
        return switch(group){case "hour" -> "giờ"; case "day" -> "ngày"; case "month" -> "tháng"; default -> "năm";};
    }
    public String excel(){return link(false,null).replace("/quan-tri/doanh-thu?","/quan-tri/bao-cao.xlsx?");}
    public String purchases(){return link(false,null).replace("/quan-tri/doanh-thu?","/quan-tri/nhap-hang?");}
    public String link(boolean csv,Integer focus){
        var uri=UriComponentsBuilder.fromPath("/quan-tri/doanh-thu"+(csv?".csv":""))
            .queryParam("type",type).queryParam("group",group);
        switch(type){
            case "day" -> uri.queryParam("day",from);
            case "month" -> uri.queryParam("month",YearMonth.from(from));
            case "year" -> uri.queryParam("year",from.getYear());
            default -> uri.queryParam("from",from).queryParam("to",to);
        }
        if(focus!=null) uri.queryParam("focus",focus);
        return uri.build().toUriString();
    }
}
