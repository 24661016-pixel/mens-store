package com.example.mens_store.service;

import com.example.mens_store.repository.*;
import org.springframework.stereotype.Service;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class BusinessInsights {
    private final SalesJpaRepository sales;
    private final ItemJpaRepository items;
    private final MemberJpaRepository users;
    private final InquiryRepository inbox;
    public BusinessInsights(SalesJpaRepository sales,ItemJpaRepository items,MemberJpaRepository users,InquiryRepository inbox){
        this.sales=sales; this.items=items; this.users=users; this.inbox=inbox;
    }
    public record Month(String label,long income,long orders){}
    public record Report(long items,long users,long orders,long income,long unread,
                         List<Month> months,Long forecast,String nextMonth){}
    @org.springframework.transaction.annotation.Transactional(readOnly=true)
    public Report summary(){
        var now=YearMonth.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        var first=now.minusMonths(6);
        var rows=sales.monthly(first.atDay(1).atStartOfDay(),now.atDay(1).atStartOfDay());
        var returns=sales.monthlyRefunds(first.atDay(1).atStartOfDay(),now.atDay(1).atStartOfDay());
        var totals=sales.totals();
        var timeline=new ArrayList<Month>();
        var fmt=DateTimeFormatter.ofPattern("MM/yyyy");
        for(int i=0;i<6;i++){
            var when=first.plusMonths(i);
            var row=rows.stream().filter(r->r.getYr()==when.getYear() && r.getMo()==when.getMonthValue()).findFirst();
            long amount=returns.stream().filter(r->r.getYr()==when.getYear() && r.getMo()==when.getMonthValue())
                .mapToLong(r->r.getRefunded()).sum();
            timeline.add(new Month(when.format(fmt),row.map(r->r.getIncome()).orElse(0L)-amount,
                row.map(r->r.getOrders()).orElse(0L)));
        }
        return new Report(items.activeCount(),users.count(),totals.getOrders(),totals.getIncome()-sales.totalRefunds(),inbox.countByState("NEW"),
            timeline,predict(timeline),now.format(fmt));
    }
    // Fit ordinary least squares on closed months only. Include zero sales between observed months.
    static Long predict(List<Month> data){
        if(data.stream().filter(m->m.orders()>0).count()<3) return null;
        int start=0;
        while(data.get(start).orders()==0) start++;
        int n=data.size()-start;
        double mid=(n-1)/2.0, sum=0,cov=0,variance=0;
        for(int i=0;i<n;i++){
            double value=data.get(start+i).income();
            sum+=value; cov+=(i-mid)*value; variance+=(i-mid)*(i-mid);
        }
        return Math.max(0L,Math.round(sum/n+(n-mid)*cov/variance));
    }
}
