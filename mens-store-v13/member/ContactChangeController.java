package com.example.mens_store.controller;

import com.example.mens_store.config.CustomerPrincipal;
import com.example.mens_store.service.ContactChangeService;
import com.example.mens_store.service.ContactCodes;
import jakarta.servlet.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/tai-khoan")
public class ContactChangeController {
    private final ContactChangeService service;
    private static final String PHONE="redirect:/tai-khoan/doi-so-dien-thoai";
    private static final String EMAIL="redirect:/tai-khoan/doi-email";
    private static final String CONFIRM="redirect:/tai-khoan/xac-nhan-email";
    private static final String LOGIN="redirect:/tai-khoan/dang-nhap";

    public ContactChangeController(ContactChangeService service) {this.service=service;}

    @GetMapping("/doi-so-dien-thoai")
    public String phone(@AuthenticationPrincipal CustomerPrincipal actor, Model model) {
        model.addAttribute("current",service.value(actor,false));
        model.addAttribute("kind","phone");
        return "customer/contact-change";
    }

    @PostMapping("/doi-so-dien-thoai")
    public String phone(@AuthenticationPrincipal CustomerPrincipal actor, Authentication authentication,
            @RequestParam(defaultValue="") String next, @RequestParam(defaultValue="") String password,
            HttpServletRequest request,HttpServletResponse response,RedirectAttributes flash) {
        try {
            boolean relogin=service.changePhone(actor,next,password);
            if (relogin) new SecurityContextLogoutHandler().logout(request,response,authentication);
            flash.addFlashAttribute("message",relogin?"Đã đổi số điện thoại. Hãy đăng nhập bằng số mới.":"Đã cập nhật số điện thoại.");
            return relogin?LOGIN:"redirect:/tai-khoan";
        } catch (ContactCodes.Invalid ex) {
            flash.addFlashAttribute("error",ex.getMessage());
            return PHONE;
        }
    }

    @GetMapping("/doi-email")
    public String email(@AuthenticationPrincipal CustomerPrincipal actor, Model model) {
        model.addAttribute("current",service.value(actor,true));
        model.addAttribute("kind","email");
        model.addAttribute("mailReady",service.canSend());
        return "customer/contact-change";
    }

    @PostMapping("/doi-email")
    public String email(@AuthenticationPrincipal CustomerPrincipal actor, HttpSession session,
            @RequestParam(defaultValue="") String next,@RequestParam(defaultValue="") String password,RedirectAttributes flash) {
        try {
            service.requestEmail(actor,session.getId(),next,password);
            return CONFIRM;
        } catch (ContactCodes.Invalid ex) {
            flash.addFlashAttribute("error",ex.getMessage());
            return EMAIL;
        }
    }

    @GetMapping("/xac-nhan-email")
    public String verify(@AuthenticationPrincipal CustomerPrincipal actor,HttpSession session,Model model,RedirectAttributes flash) {
        var target=service.pending(actor,session.getId());
        if (target==null) {
            if (!model.containsAttribute("error")) flash.addFlashAttribute("error","Vui lòng yêu cầu mã xác nhận mới.");
            else flash.addFlashAttribute("error",model.getAttribute("error"));
            return EMAIL;
        }
        model.addAttribute("kind","verify");
        model.addAttribute("target",target);
        model.addAttribute("minutes",ContactCodes.MINUTES);
        model.addAttribute("waitSeconds",service.waitSeconds(actor,session.getId()));
        return "customer/contact-change";
    }

    @PostMapping("/gui-lai-ma-email")
    public String resend(@AuthenticationPrincipal CustomerPrincipal actor,HttpSession session,RedirectAttributes flash) {
        try {
            service.resend(actor,session.getId());
            flash.addFlashAttribute("message","Đã gửi mã mới. Mã cũ đã hết hiệu lực.");
        } catch (ContactCodes.Invalid ex) {
            flash.addFlashAttribute("error",ex.getMessage());
            if (service.pending(actor,session.getId())==null) return EMAIL;
        }
        return CONFIRM;
    }

    @PostMapping("/xac-nhan-email")
    public String verify(@AuthenticationPrincipal CustomerPrincipal actor, Authentication authentication,
            HttpServletRequest request,HttpServletResponse response,
            @RequestParam(defaultValue="") String code,RedirectAttributes flash) {
        String session=request.getSession().getId();
        try {
            boolean notified=service.confirmEmail(actor,session,code.strip());
            new SecurityContextLogoutHandler().logout(request,response,authentication);
            flash.addFlashAttribute("message","Đã đổi email. Vui lòng đăng nhập lại."+
                    (notified?"":" Không gửi được thông báo đến địa chỉ cũ."));
            return LOGIN;
        } catch (ContactCodes.Invalid ex) {
            flash.addFlashAttribute("error",ex.getMessage());
            return service.pending(actor,session)==null ? EMAIL : CONFIRM;
        }
    }
}
