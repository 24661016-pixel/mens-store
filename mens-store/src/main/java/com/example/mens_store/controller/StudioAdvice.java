package com.example.mens_store.controller;

import com.example.mens_store.service.BusinessInsights;
import com.example.mens_store.repository.StaffRepository;
import com.example.mens_store.config.CustomerPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.ui.Model;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashSet;
import java.time.*;
import com.example.mens_store.repository.AdminAnalyticsRepository;

@ControllerAdvice
public class StudioAdvice {
    private final BusinessInsights reports;
    private final StaffRepository staff;
    private final AdminAnalyticsRepository analytics;
    public StudioAdvice(BusinessInsights reports, StaffRepository staff,AdminAnalyticsRepository analytics){
        this.reports=reports;this.staff=staff;this.analytics=analytics;
    }
    @ModelAttribute
    public void prepare(HttpServletRequest request, Model model, Authentication auth){
        String uri=request.getServletPath();
        if(!uri.startsWith("/quan-tri") || !"GET".equals(request.getMethod())) return;
        if(uri.equals("/quan-tri")||uri.equals("/quan-tri/")||uri.equals("/quan-tri/ai"))
            model.addAttribute("insights",reports.summary());
        if(uri.equals("/quan-tri/tai-khoan")||uri.equals("/quan-tri/tai-khoan/")){
            model.addAttribute("owner",auth!=null && !(auth.getPrincipal() instanceof CustomerPrincipal));
            YearMonth m=YearMonth.now(com.example.mens_store.dto.SalesWindow.ZONE);
            try{
                String month=request.getParameter("month");
                if(month!=null && !month.isBlank()){
                    var chosen=YearMonth.parse(month);
                    if(chosen.getYear()<2000||chosen.getYear()>2100) throw new DateTimeException("month");
                    m=chosen;
                }
            }catch(DateTimeException ex){ model.addAttribute("error","Tháng không hợp lệ. Đang hiển thị tháng hiện tại."); }
            model.addAttribute("memberMonth",m.toString());
            model.addAttribute("memberStats",analytics.customers(m.atDay(1),m.atEndOfMonth(),m.getMonthValue()));
            model.addAttribute("birthdays",analytics.birthdays(m.getMonthValue()));
            model.addAttribute("bestBuyers",analytics.topBuyers(m.atDay(1),m.atEndOfMonth(),null));
            var ids=new HashSet<Long>();
            staff.findAll().forEach(s->ids.add(s.getId()));
            model.addAttribute("staffIds",ids);
        }
    }
}
