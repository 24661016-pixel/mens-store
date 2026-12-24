package com.example.mens_store.controller;

import com.example.mens_store.dto.ContactInput;
import com.example.mens_store.entity.Inquiry;
import com.example.mens_store.repository.InquiryRepository;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ContactController {
    private final InquiryRepository inbox;
    public ContactController(InquiryRepository inbox){this.inbox=inbox;}

    @GetMapping("/lien-he")
    public String form(Model model){
        model.addAttribute("contact",new ContactInput("","",""));
        return "contact";
    }
    @PostMapping("/lien-he")
    public String send(@Valid @ModelAttribute("contact") ContactInput form,BindingResult errors,RedirectAttributes flash){
        if(errors.hasErrors()) return "contact";
        inbox.save(new Inquiry(form));
        flash.addFlashAttribute("message","Cửa hàng đã nhận được lời nhắn của bạn.");
        return "redirect:/lien-he";
    }
    @GetMapping("/quan-tri/lien-he")
    public String list(@RequestParam(defaultValue="0") int page,Model model){
        model.addAttribute("inquiries",inbox.findByStateNotOrderByIdDesc("HIDDEN",PageRequest.of(Math.max(page,0),20)));
        return "admin/inbox";
    }
    @PostMapping("/quan-tri/lien-he/{id}")
    public String handle(@PathVariable long id,@RequestParam boolean hide,RedirectAttributes flash){
        var row=inbox.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        row.handle(hide);
        inbox.save(row);
        flash.addFlashAttribute("message",hide?"Đã ẩn liên hệ.":"Đã đánh dấu xử lý.");
        return "redirect:/quan-tri/lien-he";
    }
}
