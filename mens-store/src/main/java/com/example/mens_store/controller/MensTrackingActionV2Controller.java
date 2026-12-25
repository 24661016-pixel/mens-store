package com.example.mens_store.controller;

import com.example.mens_store.service.MensTrackingActionV2Service;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Admin only: /quan-tri/** is guarded by ROLE_ADMIN in SecurityConfig. */
@Controller
public final class MensTrackingActionV2Controller {
    private static final Logger LOG = LoggerFactory.getLogger(MensTrackingActionV2Controller.class);
    private final MensTrackingActionV2Service tracking;

    public MensTrackingActionV2Controller(MensTrackingActionV2Service tracking) {
        this.tracking = tracking;
    }

    /** GET must not create a shipment code. This avoids a Whitelabel 404 for direct links. */
    @GetMapping("/quan-tri/don-hang/{id}/gan-ma-noi-bo")
    public String info(@PathVariable("id") long id, RedirectAttributes flash) {
        flash.addFlashAttribute("error", "Hãy chọn hãng và nhấn nút tạo mã trong trang chi tiết đơn hàng.");
        return "redirect:/quan-tri/don-hang/" + id + "/xu-ly";
    }

    /** Changes data only on POST with Spring Security's CSRF token. */
    @PostMapping("/quan-tri/don-hang/{id}/gan-ma-noi-bo")
    public String create(@PathVariable("id") long id,
                         @RequestParam("provider") String provider,
                         RedirectAttributes flash) {
        try {
            if (!MensTrackingActionV2Service.isProvider(provider))
                throw new IllegalArgumentException("Vui lòng chọn đơn vị vận chuyển hợp lệ");
            tracking.ensureTable();
            var ref = tracking.assign(id, provider);
            flash.addFlashAttribute("message", "Đã tạo mã theo dõi nội bộ MENS STORE: "
                + ref.code() + ". Đây không phải mã vận đơn chính thức của hãng.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        } catch (RuntimeException ex) {
            LOG.error("MENS STORE: cannot generate tracking reference for order {}", id, ex);
            flash.addFlashAttribute("error", "Không thể tạo mã theo dõi; hãy xem nhật ký máy chủ.");
        }
        return "redirect:/quan-tri/don-hang/" + id + "/xu-ly";
    }

    @GetMapping("/quan-tri/don-hang/{id}/ma-noi-bo-v2")
    @ResponseBody
    public Map<String, Object> status(@PathVariable("id") long id, HttpServletResponse response) {
        response.setHeader("Cache-Control", "private, no-store, max-age=0");
        try {
            return tracking.current(id)
                .<Map<String,Object>>map(x -> Map.of("hasCode", true, "code", x.code(), "provider", x.provider()))
                .orElseGet(() -> Map.of("hasCode", false));
        } catch (RuntimeException ex) {
            LOG.warn("MENS STORE: tracking record unavailable for order {}", id, ex);
            return Map.of("hasCode", false, "unavailable", true);
        }
    }
}
