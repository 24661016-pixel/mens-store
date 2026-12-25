package com.example.mens_store.controller;

import com.example.mens_store.service.MensStockIntakeGuard;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class StockWatchController {
    private final MensStockIntakeGuard guard;
    public StockWatchController(MensStockIntakeGuard guard){this.guard=guard;}

    @GetMapping("/quan-tri/canh-bao-kho")
    public String preview(){return "admin/stock-watch :: preview";}

    @PostMapping("/quan-tri/canh-bao-kho/{id}/luu")
    public Object save(@PathVariable int id,@RequestParam Map<String,String> fields,
                       @RequestHeader(name="X-Stock-Edit",defaultValue="") String header,
                       Principal principal, RedirectAttributes flash){
        boolean quick="1".equals(header);
        try{
            String reason=fields.getOrDefault("reason","").strip();
            if(reason.isEmpty()||reason.length()>255)
                throw new IllegalArgumentException("Vui lòng ghi lý do điều chỉnh, tối đa 255 ký tự.");
            guard.apply(id,fields,reason,principal.getName());
        }catch(IllegalArgumentException e){
            if(quick)return ResponseEntity.status(HttpStatus.CONFLICT).cacheControl(CacheControl.noStore())
                .body(Map.of("message",e.getMessage()));
            flash.addFlashAttribute("error",e.getMessage());
            return "redirect:/quan-tri/san-pham";
        }
        if(quick)return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("saved",true));
        flash.addFlashAttribute("message","Đã lưu tồn kho theo size và cập nhật tổng.");
        return "redirect:/quan-tri/san-pham";
    }
}
