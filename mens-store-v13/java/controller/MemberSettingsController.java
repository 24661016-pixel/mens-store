package com.example.mens_store.controller;

import com.example.mens_store.config.CustomerPrincipal;
import com.example.mens_store.dto.ProfileInput;
import com.example.mens_store.repository.CustomerAccountRepository;
import com.example.mens_store.service.MemberSettings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class MemberSettingsController {
    private final MemberSettings settings;
    private final CustomerAccountRepository accounts;
    public MemberSettingsController(MemberSettings settings, CustomerAccountRepository accounts){
        this.settings=settings;this.accounts=accounts;
    }
    @GetMapping({"/admin","/admin/"})
    public String admin(){return "redirect:/quan-tri";}

    @GetMapping("/tai-khoan/cai-dat")
    public String edit(@AuthenticationPrincipal CustomerPrincipal principal,Model model){
        var user=accounts.findById(principal.accountId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("profile",new ProfileInput(user.fullName(),user.address()));
        return "customer/settings";
    }
    @PostMapping("/tai-khoan/cai-dat")
    public String save(@AuthenticationPrincipal CustomerPrincipal principal,@Valid @ModelAttribute("profile") ProfileInput profile,
                       BindingResult errors, RedirectAttributes flash){
        if(errors.hasErrors()) return "customer/settings";
        settings.revise(principal.accountId(),profile);
        flash.addFlashAttribute("message","Đã cập nhật hồ sơ.");
        return "redirect:/tai-khoan/cai-dat";
    }
    @PostMapping("/tai-khoan/cai-dat/mat-khau")
    public String password(@AuthenticationPrincipal CustomerPrincipal principal, Authentication auth,
            @RequestParam String current, @RequestParam String next, @RequestParam String confirm,
            HttpServletRequest request, HttpServletResponse response, RedirectAttributes flash){
        String error=settings.change(principal.accountId(),current,next,confirm);
        if(error!=null){
            flash.addFlashAttribute("error",error);
            return "redirect:/tai-khoan/cai-dat";
        }
        new SecurityContextLogoutHandler().logout(request,response,auth);
        return "redirect:/tai-khoan/dang-nhap?reset";
    }
    @PostMapping("/quan-tri/tai-khoan/{id}/phan-quyen")
    public String assign(@PathVariable long id,@RequestParam boolean grant,Authentication auth,RedirectAttributes flash){
        if(auth.getPrincipal() instanceof CustomerPrincipal) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        settings.assign(id,grant);
        flash.addFlashAttribute("message","Đã đổi vai trò. Tài khoản cần đăng nhập lại.");
        return "redirect:/quan-tri/tai-khoan";
    }
}
