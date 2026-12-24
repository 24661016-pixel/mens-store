package com.example.mens_store.controller;

import com.example.mens_store.service.RefundService;
import java.security.Principal;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/quan-tri/ho-tro-khach-hang")
public class RefundController {
    private final RefundService refunds;
    public RefundController(RefundService refunds){this.refunds=refunds;}

    @ControllerAdvice(assignableTypes=MensAdminCareController.class)
    public static class Settlements {
        private final RefundService refunds;
        private final com.example.mens_store.service.MensCustomerCare care;
        public Settlements(RefundService refunds,com.example.mens_store.service.MensCustomerCare care){
            this.refunds=refunds;this.care=care;
        }
        @ModelAttribute
        public void options(Model model, jakarta.servlet.http.HttpServletRequest request){
            if("GET".equals(request.getMethod())){
                model.addAttribute("returnReasons",care.returnReasons());
                model.addAttribute("settlements",refunds.completed());
                model.addAttribute("refundNow",RefundService.now().toString());
            }
        }
    }
    @PostMapping("/tra-hang/{id}/hoan-tien")
    public String record(@PathVariable long id,@RequestParam String amount,@RequestParam String method,
                         @RequestParam String refundedAt,@RequestParam(defaultValue="false") boolean acknowledged,
                         Principal user,RedirectAttributes flash){
        try{
            refunds.record(id,Long.parseLong(amount),method,LocalDateTime.parse(refundedAt),user.getName(),acknowledged);
            flash.addFlashAttribute("message","Đã ghi nhận tiền trả hàng. Báo cáo đã trừ khoản này theo ngày hoàn.");
        }catch(NumberFormatException | DateTimeParseException ex){
            flash.addFlashAttribute("error","Nhập số tiền nguyên theo đồng và thời gian hoàn hợp lệ.");
        }catch(IllegalArgumentException ex){
            flash.addFlashAttribute("error",ex.getMessage());
        }
        return "redirect:/quan-tri/ho-tro-khach-hang";
    }
}
