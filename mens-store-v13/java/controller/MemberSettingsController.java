package com.example.mens_store.controller;

import com.example.mens_store.config.CustomerPrincipal;
import com.example.mens_store.service.MemberSettings;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class MemberSettingsController {
    private final MemberSettings settings;
    public MemberSettingsController(MemberSettings settings){this.settings=settings;}
    @GetMapping({"/admin","/admin/"})
    public String admin(){return "redirect:/quan-tri";}

    @PostMapping("/quan-tri/tai-khoan/{id}/phan-quyen")
    public String assign(@PathVariable long id,@RequestParam boolean grant,Authentication auth,RedirectAttributes flash){
        if(auth.getPrincipal() instanceof CustomerPrincipal) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        settings.assign(id,grant);
        flash.addFlashAttribute("message","Đã đổi vai trò. Tài khoản cần đăng nhập lại.");
        return "redirect:/quan-tri/tai-khoan";
    }
}
