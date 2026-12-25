package com.example.mens_store.controller;

import com.example.mens_store.service.MensCommerce;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class MensTrackingController {
    private final MensCommerce commerce;
    public MensTrackingController(MensCommerce commerce) { this.commerce=commerce; }
    private static void privateResponse(HttpServletResponse response) {
        response.setHeader("Cache-Control","no-store, private");
        response.setHeader("Referrer-Policy","no-referrer");
        response.setHeader("X-Robots-Tag","noindex, nofollow");
    }
    @GetMapping("/theo-doi")
    public String search(HttpServletResponse response) {
        privateResponse(response);
        return "mens/tracking-search";
    }
    @PostMapping("/theo-doi")
    public String lookup(@RequestParam String orderCode,@RequestParam String accessKey,Model model,
                         HttpServletResponse response) {
        privateResponse(response);
        String code=orderCode.trim().toUpperCase(java.util.Locale.ROOT);
        String key=accessKey.trim();
        if (!commerce.validTracking(code,key)) {
            model.addAttribute("trackingError","Mã đơn hoặc mã tra cứu không hợp lệ");
            return "mens/tracking-search";
        }
        return "redirect:/theo-doi/"+code+"/"+key;
    }
    @GetMapping("/theo-doi/{code}/{key}")
    public String show(@PathVariable String code,@PathVariable String key,Model model,
                       HttpServletResponse response) {
        privateResponse(response);
        if (!commerce.validTracking(code,key)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        try {
            model.addAttribute("shipment",commerce.shipment(code));
            model.addAttribute("trackingKey",key);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return "mens/tracking-detail";
    }
}
