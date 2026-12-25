package com.example.mens_store.controller;

import com.example.mens_store.model.AccountValidationException;
import com.example.mens_store.model.ForgotPasswordForm;
import com.example.mens_store.model.ResetPasswordForm;
import com.example.mens_store.service.PasswordResetService;
import com.example.mens_store.service.PasswordResetService.Ticket;
import com.example.mens_store.service.PasswordResetService.Problem;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class PasswordResetController {
    private static final String FORGOT="/tai-khoan/quen-mat-khau";
    private static final String RESET="/tai-khoan/dat-lai-mat-khau";
    private static final String KEY=PasswordResetController.class.getName()+".ticket";
    private final PasswordResetService resets;
    public PasswordResetController(PasswordResetService resets){this.resets=resets;}

    @InitBinder("forgotPasswordForm")
    public void forgotBinder(WebDataBinder binder){binder.setAllowedFields("email");}
    @InitBinder("resetPasswordForm")
    public void resetBinder(WebDataBinder binder){binder.setAllowedFields("password","confirmPassword");}

    @ModelAttribute
    public void privatePage(HttpServletResponse response, Model model){
        response.setHeader("Referrer-Policy","no-referrer");
        response.setHeader("Cache-Control","no-store, private, max-age=0");
        model.addAttribute("mailConfigured",resets.isMailConfigured());
        model.addAttribute("minutes",PasswordResetService.MINUTES);
    }

    private Ticket current(HttpSession session){
        return session.getAttribute(KEY) instanceof Ticket t ? t : null;
    }
    private String restart(HttpSession session,RedirectAttributes flash,String reason){
        session.removeAttribute(KEY);
        flash.addFlashAttribute("recoveryError",reason);
        return "redirect:"+FORGOT;
    }
    @GetMapping(FORGOT)
    public String forgot(Model model,HttpSession session){
        model.addAttribute("forgotPasswordForm",new ForgotPasswordForm());
        model.addAttribute("canResume",resets.live(current(session)));
        return "customer/forgot-password";
    }
    @PostMapping(FORGOT)
    public String send(@Valid @ModelAttribute("forgotPasswordForm") ForgotPasswordForm form, BindingResult errors,
                       HttpServletRequest request,HttpSession session,Model model){
        if(!errors.hasErrors()){
            try {
                var ticket=resets.request(form.getEmail(),request.getRemoteAddr());
                session.setAttribute(KEY,ticket);
                return "redirect:"+RESET;
            } catch(Problem problem){model.addAttribute("recoveryError",problem.getMessage());}
        }
        model.addAttribute("canResume",resets.live(current(session)));
        return "customer/forgot-password";
    }
    @GetMapping(RESET)
    public String form(HttpSession session,Model model,RedirectAttributes flash){
        var ticket=current(session);
        if(!resets.live(ticket))return restart(session,flash,"Phiên khôi phục đã hết hạn. Vui lòng yêu cầu mã mới.");
        if(ticket.verified()){
            model.addAttribute("resetPasswordForm",new ResetPasswordForm());
            return "customer/reset-password";
        }
        model.addAttribute("target",ticket.masked());
        model.addAttribute("waitSeconds",resets.waitSeconds(ticket));
        return "customer/reset-code";
    }
    @PostMapping(value=RESET,params="step=resend")
    public String resend(HttpSession session,HttpServletRequest request,RedirectAttributes flash){
        var ticket=current(session);
        if(!resets.live(ticket)||ticket.verified())return "redirect:"+RESET;
        try {
            var fresh=resets.resend(ticket,request.getRemoteAddr());
            session.setAttribute(KEY,fresh);
            flash.addFlashAttribute("resent",true);
        } catch(Problem ex){flash.addFlashAttribute("recoveryError",ex.getMessage());}
        return "redirect:"+RESET;
    }
    @PostMapping(value=RESET,params="step=verify")
    public String verify(@RequestParam(defaultValue="") String code,HttpSession session,
                         HttpServletRequest request,RedirectAttributes flash){
        var ticket=current(session);
        if(ticket!=null && ticket.verified())return "redirect:"+RESET;
        try {
            resets.verify(ticket,code);
            request.changeSessionId();
        } catch(Problem ex){
            if(!resets.live(ticket))return restart(session,flash,ex.getMessage());
            flash.addFlashAttribute("recoveryError",ex.getMessage());
        }
        return "redirect:"+RESET;
    }
    @PostMapping(value=RESET,params="step=save")
    public String save(@Valid @ModelAttribute("resetPasswordForm") ResetPasswordForm form,
                       BindingResult errors,HttpSession session,RedirectAttributes flash){
        var ticket=current(session);
        if(!resets.live(ticket)||!ticket.verified())return "redirect:"+RESET;
        try {
            if(!errors.hasErrors()){
                resets.reset(ticket,form);
                session.removeAttribute(KEY);
                return "redirect:/tai-khoan/dang-nhap?reset";
            }
        } catch(AccountValidationException ex){errors.rejectValue(ex.field(),"invalid",ex.getMessage());}
          catch(Problem ex){return restart(session,flash,ex.getMessage());}
        finally {form.setPassword(null);form.setConfirmPassword(null);}
        return "customer/reset-password";
    }
}
