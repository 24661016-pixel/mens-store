package com.example.mens_store.controller;

import com.example.mens_store.repository.OrderRepository;
import com.example.mens_store.service.MensCommerce;
import com.example.mens_store.service.MensCustomerCare;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/** Stable detail route. No database access from Thymeleaf property expressions. */
@Controller
public class MensAdminOrderDetailController {
    private final OrderRepository orders;
    private final MensCommerce commerce;
    private final MensCustomerCare care;
    public MensAdminOrderDetailController(OrderRepository orders,MensCommerce commerce,MensCustomerCare care){
        this.orders=orders;this.commerce=commerce;this.care=care;
    }
    @GetMapping("/quan-tri/don-hang/{id}/xu-ly")
    public String detail(@PathVariable long id,Model model){
        if(id<=0)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        try{
            var order=orders.get(id);
            model.addAttribute("order",order);
            model.addAttribute("lines",orders.lines(id));
            model.addAttribute("careRequests",care.requests(id));
            model.addAttribute("orderLabels",Map.of(
                "CHO_XAC_NHAN","Chờ xác nhận","DA_XAC_NHAN","Đã xác nhận",
                "DANG_GIAO","Đang giao hàng","HOAN_TAT","Hoàn tất","DA_HUY","Đã hủy"));
            model.addAttribute("paymentLabels",Map.of(
                "CHUA_THANH_TOAN","Chưa thanh toán","CHO_KIEM_TRA","Chờ kiểm tra chuyển khoản",
                "DA_THANH_TOAN","Đã thanh toán"));
            // Shipping add-on may be temporarily unavailable. Never hide all order data because of it.
            try {
                model.addAttribute("shipping",commerce.shipment(order.code()));
                model.addAttribute("shippingEta",commerce.etaInput(id));
                model.addAttribute("shippingCarrier",commerce.carrier(id));
                model.addAttribute("shippingTracking",commerce.trackingNumber(id));
                model.addAttribute("shippingAvailable",true);
            }catch(org.springframework.dao.DataAccessException | IllegalArgumentException ex){
                model.addAttribute("shippingAvailable",false);
            }
            return "admin/mens-order-detail";
        }catch(IllegalArgumentException ex){throw new ResponseStatusException(HttpStatus.NOT_FOUND);}
    }
}
