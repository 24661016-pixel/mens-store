package com.example.mens_store.controller;
import com.example.mens_store.dto.SalesWindow;
import com.example.mens_store.service.ProfitService;
import com.example.mens_store.service.ProfitExcel;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.ui.Model;
import java.io.IOException;
import java.time.*;
import java.util.*;

@Controller
@RequestMapping("/quan-tri/bao-cao")
public class ProfitController {
    private final ProfitService service;
    public ProfitController(ProfitService service){this.service=service;}
    private static boolean sample(Map<String,String> q){return "sample".equals(q.get("source"));}
    private static LocalDate today(Map<String,String> q){return sample(q)?ProfitService.EXAMPLE:LocalDate.now(SalesWindow.ZONE);}
    private ProfitService.Report load(Map<String,String> q){
        var w=SalesWindow.parse(q,today(q));
        return sample(q)?ProfitService.sample(w):service.live(w);
    }
    @GetMapping
    public String screen(@RequestParam Map<String,String> q,Model m){
        m.addAttribute("values",q);m.addAttribute("demo",sample(q));m.addAttribute("today",today(q));
        try{m.addAttribute("report",load(q));}
        catch(IllegalArgumentException e){m.addAttribute("filterError",e.getMessage());}
        return "admin/profit";
    }
    @GetMapping("/loi-nhuan.xlsx")
    public ResponseEntity<byte[]> excel(@RequestParam Map<String,String> q)throws IOException{
        try{
            var report=load(q);
            String name=(report.demo()?"mens-store-mau-":"mens-store-lai-")+report.period().from()+"_"+report.period().to()+".xlsx";
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(name).build().toString())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(ProfitExcel.build(report));
        }catch(IllegalArgumentException e){
            return ResponseEntity.badRequest().contentType(new MediaType("text","plain",java.nio.charset.StandardCharsets.UTF_8))
                .body(e.getMessage().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
}
