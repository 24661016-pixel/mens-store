package com.example.mens_store.controller;

import com.example.mens_store.config.CustomerPrincipal;
import com.example.mens_store.service.MensCommerce;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class MensLoyaltyController {
    private final MensCommerce commerce;
    public MensLoyaltyController(MensCommerce commerce) { this.commerce=commerce; }
    @GetMapping("/tai-khoan/diem-thuong")
    public String wallet(Authentication auth,Model model) {
        if (auth==null || !(auth.getPrincipal() instanceof CustomerPrincipal user))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        model.addAttribute("pointsBalance",commerce.pointsBalance(user.accountId()));
        model.addAttribute("pointEvents",commerce.pointEvents(user.accountId()));
        return "mens/loyalty-wallet";
    }
}
