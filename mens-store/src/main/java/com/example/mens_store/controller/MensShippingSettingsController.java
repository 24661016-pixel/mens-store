package com.example.mens_store.controller;

import com.example.mens_store.service.MensAutoShipping;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** The existing SecurityConfig restricts /quan-tri/** to ROLE_ADMIN. */
@Controller
@RequestMapping("/quan-tri")
public class MensShippingSettingsController {
    private static final Logger LOG = LoggerFactory.getLogger(MensShippingSettingsController.class);
    private final MensAutoShipping shipping;

    public MensShippingSettingsController(MensAutoShipping shipping) {
        this.shipping = shipping;
    }

    @GetMapping("/cau-hinh-van-chuyen")
    public String show(Model model) {
        model.addAttribute("shippingPolicy", shipping.policy());
        model.addAttribute("shippingPendingCount", shipping.pendingCount());
        return "admin/mens-shipping-settings";
    }

    @PostMapping("/cau-hinh-van-chuyen/chay-ngay")
    public String runNow(RedirectAttributes redirect) {
        try {
            var policy = shipping.policy();
            if (!policy.enabled()) {
                redirect.addFlashAttribute("error", "Chưa bật phân công tự động. Hãy chọn hãng và bật tính năng trước.");
            } else {
                int count = shipping.assignNow();
                redirect.addFlashAttribute("message", "Đã phân công hãng dự kiến cho " + count + " đơn hàng.");
            }
        } catch (RuntimeException ex) {
            LOG.error("MENS STORE: manual auto-shipping assignment failed", ex);
            redirect.addFlashAttribute("error", "Phân công gặp lỗi. Hãy kiểm tra nhật ký Spring Boot.");
        }
        return "redirect:/quan-tri/cau-hinh-van-chuyen";
    }

    @PostMapping("/cau-hinh-van-chuyen")
    public String save(@RequestParam String provider,
                       @RequestParam(defaultValue = "false") boolean enabled,
                       RedirectAttributes redirect) {
        try {
            shipping.updatePolicy(provider, enabled);
            if (enabled) shipping.assignConfirmedOrders();
            redirect.addFlashAttribute("message", "Đã lưu cấu hình đơn vị vận chuyển dự kiến.");
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/quan-tri/cau-hinh-van-chuyen";
    }
}
