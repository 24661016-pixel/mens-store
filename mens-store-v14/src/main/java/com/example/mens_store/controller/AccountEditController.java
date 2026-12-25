package com.example.mens_store.controller;

import com.example.mens_store.config.CustomerPrincipal;
import com.example.mens_store.dto.*;
import com.example.mens_store.service.AccountEditor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/tai-khoan")
public class AccountEditController {
    private final AccountEditor editor;
    public AccountEditController(AccountEditor editor) { this.editor = editor; }

    @GetMapping("/chinh-sua")
    public String form(@AuthenticationPrincipal CustomerPrincipal user, Model model) {
        model.addAttribute("edit", editor.current(user));
        return "customer/edit";
    }

    @PostMapping("/chinh-sua")
    public String update(@AuthenticationPrincipal CustomerPrincipal user,
                         @Valid @ModelAttribute("edit") AccountEdit edit, BindingResult errors,
                         RedirectAttributes flash) {
        if (errors.hasErrors()) return "customer/edit";
        editor.update(user, edit);
        flash.addFlashAttribute("message","Đã lưu thông tin cá nhân.");
        return "redirect:/tai-khoan";
    }

    @GetMapping("/doi-mat-khau")
    public String password(Model model) {
        model.addAttribute("change", new PasswordEdit("", "", ""));
        return "customer/password";
    }

    @PostMapping("/doi-mat-khau")
    public String change(@AuthenticationPrincipal CustomerPrincipal user,
                         @Valid @ModelAttribute("change") PasswordEdit edit, BindingResult errors,
                         HttpServletRequest request, HttpServletResponse response, Authentication auth,
                         RedirectAttributes flash) {
        if (!errors.hasErrors()) {
            if (!edit.replacement().equals(edit.confirmation()))
                errors.rejectValue("confirmation","mismatch","Xác nhận mật khẩu không khớp.");
            else if (edit.current().equals(edit.replacement()))
                errors.rejectValue("replacement","same","Chọn mật khẩu khác mật khẩu hiện tại.");
            else if (!editor.changePassword(user, edit))
                errors.rejectValue("current","incorrect","Mật khẩu hiện tại chưa đúng.");
        }
        if (errors.hasErrors()) return "customer/password";
        new SecurityContextLogoutHandler().logout(request, response, auth);
        flash.addFlashAttribute("message","Đổi mật khẩu thành công. Hãy đăng nhập bằng mật khẩu mới.");
        return "redirect:/tai-khoan/dang-nhap";
    }
}
