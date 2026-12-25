package com.example.mens_store.controller;

import com.example.mens_store.service.MensCustomerCare;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class MensAdminCareController {
    private final MensCustomerCare care;
    public MensAdminCareController(MensCustomerCare care){this.care=care;}
    @GetMapping("/quan-tri/ho-tro-khach-hang")
    public String index(Model model){
        model.addAttribute("requests",care.allRequests());
        model.addAttribute("reviews",care.allReviews());
        return "admin/mens-customer-care";
    }
    @PostMapping("/quan-tri/ho-tro-khach-hang/tra-hang/{id}")
    public String processReturn(@PathVariable long id,@RequestParam String status,
                                @RequestParam(required=false) String adminNote,RedirectAttributes flash){
        try{
            care.processReturn(id,status,adminNote);
            flash.addFlashAttribute("message","Đã cập nhật yêu cầu trả hàng");
        }catch(IllegalArgumentException ex){flash.addFlashAttribute("error",ex.getMessage());}
        return "redirect:/quan-tri/ho-tro-khach-hang";
    }
    @PostMapping("/quan-tri/ho-tro-khach-hang/danh-gia/{id}")
    public String moderate(@PathVariable long id,@RequestParam boolean visible,RedirectAttributes flash){
        try{
            care.moderateReview(id,visible);
            flash.addFlashAttribute("message","Đã cập nhật đánh giá");
        }catch(IllegalArgumentException ex){flash.addFlashAttribute("error",ex.getMessage());}
        return "redirect:/quan-tri/ho-tro-khach-hang";
    }
}
