package com.example.mens_store.controller;

import com.example.mens_store.service.MensCommerce;
import com.example.mens_store.service.MensTrackingActionV2Service;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class MensShippingAdminController {
    private final MensCommerce commerce;
    private final MensTrackingActionV2Service trackingReferences;
    public MensShippingAdminController(MensCommerce commerce, MensTrackingActionV2Service trackingReferences) {
        this.commerce=commerce;
        this.trackingReferences=trackingReferences;
    }
    @PostMapping("/quan-tri/don-hang/{id}/giao-hang")
    public String update(@PathVariable long id,@RequestParam String eta,
                         @RequestParam(required=false) String carrier,
                         @RequestParam(required=false) String trackingNumber,RedirectAttributes flash) {
        try {
            // Keep existing internal tracking reference bound to its original carrier.
            String requestedProvider = normalizeProvider(carrier);
            if (requestedProvider != null && (trackingNumber == null || trackingNumber.isBlank())) {
                try {
                    var existingReference = trackingReferences.current(id);
                    if (existingReference.isPresent()
                            && !requestedProvider.equals(existingReference.get().provider())) {
                        flash.addFlashAttribute("error", "Đơn đã có mã theo dõi nội bộ của hãng khác."
                            + " Không tự đổi hãng; hãy xử lý thủ công trước khi lưu.");
                        return "redirect:/quan-tri/don-hang/" + id;
                    }
                } catch (org.springframework.dao.DataAccessException ignored) {
                    // The additive tracking table might not exist before the first save.
                }
            }
            commerce.updateShipment(id,LocalDateTime.parse(eta),carrier,trackingNumber);
            // MENS_AUTO_REFERENCE_ON_SHIPPING_SAVE_V1
            // The store's internal MT- reference is NEVER an official courier waybill.
            String providerCode = normalizeProvider(carrier);
            if (providerCode != null && (trackingNumber == null || trackingNumber.isBlank())) {
                try {
                    trackingReferences.ensureTable();
                    var ref = trackingReferences.assign(id, providerCode);
                    flash.addFlashAttribute("message", "Đã lưu vận chuyển. Mã theo dõi MENS STORE: "
                        + ref.code() + " (không phải mã vận đơn của hãng).");
                } catch (IllegalArgumentException | IllegalStateException ex) {
                    // Saving the carrier succeeded, but assigning a store reference did not.
                    flash.addFlashAttribute("message", "Đã lưu thông tin vận chuyển.");
                    flash.addFlashAttribute("error", "Chưa tạo mã theo dõi nội bộ: " + ex.getMessage());
                } catch (RuntimeException ex) {
                    org.slf4j.LoggerFactory.getLogger(MensShippingAdminController.class)
                        .error("MENS STORE: failed to create internal reference for order {}", id, ex);
                    flash.addFlashAttribute("message", "Đã lưu thông tin vận chuyển.");
                    flash.addFlashAttribute("error", "Chưa tạo được mã nội bộ; kiểm tra nhật ký máy chủ.");
                }
            } else {
                flash.addFlashAttribute("message", "Đã lưu thông tin vận chuyển."
                    + " Mã vận đơn chính thức chỉ nhập khi hãng đã cấp.");
            }
        } catch (IllegalArgumentException | DateTimeParseException ex) {
            flash.addFlashAttribute("error","Vui lòng kiểm tra ngày dự kiến và thông tin vận chuyển");
        }
        return "redirect:/quan-tri/don-hang/"+id;
    }

    /** Recognize only supported labels, never invent a carrier or a real waybill. */
    private static String normalizeProvider(String carrier) {
        if (carrier == null) return null;
        String value = carrier.strip().toUpperCase(java.util.Locale.ROOT);
        if (value.equals("GHN") || value.startsWith("GHN (")
                || value.equals("GIAO HÀNG NHANH")) return "GHN";
        if (value.equals("GHTK") || value.startsWith("GHTK (")
                || value.equals("GIAO HÀNG TIẾT KIỆM")) return "GHTK";
        if (value.equals("VIETTEL_POST") || value.equals("VTP")
                || value.startsWith("VIETTEL POST")) return "VIETTEL_POST";
        return null;
    }
}
