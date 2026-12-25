package com.example.mens_store.controller;

import com.example.mens_store.dto.SalesWindow;
import com.example.mens_store.service.RevenueService;
import com.example.mens_store.repository.ReceiptRepository;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.*;

@Controller
@RequestMapping("/quan-tri")
public class RevenueController {
    private final RevenueService revenue;
    private final ReceiptRepository receipts;
    public RevenueController(RevenueService revenue,ReceiptRepository receipts){
        this.revenue=revenue;
        this.receipts=receipts;
    }

    private RevenueService.Report report(Map<String,String> q, LocalDate today){
        var window=SalesWindow.parse(q,today);
        Integer focus=null;
        if(q.containsKey("focus")){
            try{focus=Integer.valueOf(q.get("focus"));}
            catch(NumberFormatException e){throw new IllegalArgumentException("Mốc thời gian không hợp lệ.");}
        }
        return revenue.load(window,focus);
    }
    @org.springframework.transaction.annotation.Transactional(readOnly=true)
    @GetMapping("/doanh-thu")
    public String show(@RequestParam Map<String,String> q,Model model){
        LocalDate today=LocalDate.now(SalesWindow.ZONE);
        model.addAttribute("today",today);
        try {
            var report=report(q,today);
            model.addAttribute("sales",report);
            model.addAttribute("window",report.window());
            model.addAttribute("receipts",receipts.find(report,q));
        }catch(IllegalArgumentException error){
            model.addAttribute("filterError",error.getMessage());
        }
        model.addAttribute("values",q);
        return "admin/revenue";
    }
    @GetMapping("/doanh-thu.csv")
    public ResponseEntity<byte[]> download(@RequestParam Map<String,String> q){
        try{
            var r=report(q,LocalDate.now(SalesWindow.ZONE));
            String filename="mens-store-"+r.window().from()+"_"+r.window().to()+".csv";
            return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+filename+"\"")
                .body(revenue.export(r));
        }catch(IllegalArgumentException error){
            return ResponseEntity.badRequest().contentType(MediaType.parseMediaType("text/plain;charset=UTF-8"))
                .body(error.getMessage().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
}
