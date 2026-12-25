package com.example.mens_store.controller;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.example.mens_store.model.*;
import com.example.mens_store.service.*;
import java.util.*;

@Controller
public class CheckoutController {
    private static final String KEY="MS_CART_CHECKOUT";
    private record Selection(Long owner,Map<CartKey,Integer> lines,String token,long createdAt) {}
    private final CartService cart;
    private final OrderService orders;
    private final CustomerAccountService customers;
    private final BankTransferService transfers;
    public CheckoutController(CartService cart,OrderService orders,CustomerAccountService customers,BankTransferService transfers){this.cart=cart;this.orders=orders;this.customers=customers;this.transfers=transfers;}
    @GetMapping("/dat-hang")
    public String form(HttpSession session,Model model,Authentication auth,RedirectAttributes flash){
        synchronized(session){
            var lines=cart.values(session);var items=cart.items(lines);
            if(lines.isEmpty())return "redirect:/gio-hang";
            if(items.size()!=lines.size() || items.stream().anyMatch(i->!i.sizeValid() || !cart.isVisible(i.product().id()))) {
                flash.addFlashAttribute("error","Hãy chọn size cho các sản phẩm còn thiếu hoặc bỏ sản phẩm đã ngừng bán.");return "redirect:/gio-hang";
            }
            var selected=new Selection(cart.currentAccountId(),Map.copyOf(lines),UUID.randomUUID().toString(),System.currentTimeMillis());
            session.setAttribute(KEY,selected);model.addAttribute("checkoutForm",CheckoutSupport.prefill(customers,auth));populate(model,selected,items);return "checkout";
        }
    }
    private void populate(Model m,Selection s,List<CartItem> items){
        m.addAttribute("directPurchase",false);m.addAttribute("checkoutToken",s.token());CheckoutSupport.summary(m,items,transfers);
    }
    @PostMapping("/dat-hang")
    public String place(@Valid @ModelAttribute("checkoutForm") CheckoutForm form,BindingResult errors,@RequestParam(required=false) String checkoutToken,HttpSession session,Model model,Authentication auth,RedirectAttributes flash){
        synchronized(session){
            Long owner=cart.currentAccountId();
            if(!(session.getAttribute(KEY) instanceof Selection s) || !Objects.equals(owner,s.owner()) || !s.token().equals(checkoutToken) || System.currentTimeMillis()-s.createdAt()>30*60*1000L || !cart.values(session).equals(s.lines())) {
                flash.addFlashAttribute("error","Phiên đặt hàng đã hết hạn hoặc giỏ hàng đã thay đổi. Hãy mở lại giỏ hàng.");return "redirect:/gio-hang";
            }
            populate(model,s,cart.items(s.lines()));if(errors.hasErrors())return "checkout";
            if("CHUYEN_KHOAN".equals(form.getPaymentMethod()) && !transfers.isConfigured()){model.addAttribute("checkoutError","Chuyển khoản chưa sẵn sàng. Vui lòng chọn COD.");return "checkout";}
            try{
                OrderReceipt receipt=orders.place(form,s.lines(),owner);session.removeAttribute(KEY);
                if(owner==null)cart.clearGuest(session);
                return CheckoutSupport.receipt(session,owner,receipt.code());
            }catch(IllegalArgumentException|ArithmeticException ex){model.addAttribute("checkoutError",ex.getMessage());return "checkout";}
        }
    }
    @GetMapping("/dat-hang/thanh-cong") public String success(){return "redirect:/san-pham";}
}
