package com.example.mens_store.controller;

import com.example.mens_store.dto.SalesWindow;
import com.example.mens_store.service.PurchaseService;
import com.example.mens_store.service.PurchaseService.Input;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.util.MultiValueMap;
import org.springframework.ui.Model;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.*;
import java.util.*;

@Controller
@RequestMapping("/quan-tri/nhap-hang")
public class PurchaseController {
    private final PurchaseService service;
    public PurchaseController(PurchaseService service){this.service=service;}
    @GetMapping
    public String screen(@RequestParam Map<String,String> query,Model model){
        LocalDate today=LocalDate.now(SalesWindow.ZONE);
        model.addAttribute("today",today);
        model.addAttribute("values",query);
        model.addAttribute("products",service.options());
        if(!model.containsAttribute("token"))model.addAttribute("token",UUID.randomUUID().toString());
        try{
            var window=SalesWindow.parse(query,today);
            model.addAttribute("window",window);
            model.addAttribute("purchases",service.history(window));
        }catch(IllegalArgumentException e){model.addAttribute("filterError",e.getMessage());}
        return "admin/purchases";
    }
    private static String field(MultiValueMap<String,String> q,String name,int i){
        var values=q.get(name);
        if(values==null||i>=values.size())throw new IllegalArgumentException("Phiếu chưa đủ dữ liệu.");
        return values.get(i).strip();
    }
    @PostMapping
    public String save(@RequestParam MultiValueMap<String,String> q,Principal user,RedirectAttributes flash,Model model){
        String token=q.getFirst("token");
        try{
            int size=q.getOrDefault("product",List.of()).size();
            if(size==0||size>100)throw new IllegalArgumentException("Chọn từ 1 đến 100 dòng hàng.");
            for(String key:List.of("size","qty","base","rate","sale"))
                if(!q.containsKey(key)||q.get(key).size()!=size)throw new IllegalArgumentException("Phiếu chưa đủ dữ liệu.");
            var rows=new ArrayList<Input>();
            for(int i=0;i<size;i++){
                String rate=field(q,"rate",i).replace(',','.');
                if(!rate.matches("[0-9]{1,3}(\\.[0-9]{1,2})?"))throw new IllegalArgumentException("Nhập thuế suất từ 0 đến 100%, tối đa hai số thập phân.");
                rows.add(new Input(Integer.parseInt(field(q,"product",i)),field(q,"size",i),
                    Integer.parseInt(field(q,"qty",i)),Long.parseLong(field(q,"base",i)),new BigDecimal(rate),
                    Long.parseLong(field(q,"sale",i))));
            }
            LocalDate date=LocalDate.parse(field(q,"date",0));
            long id=service.save(token,date,q.getFirst("supplier"),q.getFirst("reference"),q.getFirst("note"),
                rows,"yes".equals(q.getFirst("publish")),user.getName());
            flash.addFlashAttribute("message","Đã lưu phiếu PN-"+String.format(Locale.ROOT,"%06d",id)+" và cộng tồn kho.");
            return "redirect:/quan-tri/nhap-hang?type=month&month="+YearMonth.from(date);
        }catch(DuplicateKeyException e){
            model.addAttribute("error","Phiếu hoặc số hóa đơn của nhà cung cấp đã tồn tại. Không cộng tồn lần nữa.");
        }catch(NumberFormatException|DateTimeException e){
            model.addAttribute("error","Kiểm tra ngày nhập, sản phẩm và các số tiền nguyên theo đồng.");
        }catch(IllegalArgumentException e){model.addAttribute("error",e.getMessage());}
        if(token!=null&&token.matches("[a-f0-9-]{36}"))model.addAttribute("token",token);
        model.addAttribute("draft",q);
        return screen(Map.of(),model);
    }
}
