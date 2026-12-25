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
import com.example.mens_store.repository.ShopRepository;
import com.example.mens_store.service.*;
import java.util.*;

@Controller
@RequestMapping("/dat-hang/mua-ngay")
public class DirectCheckoutController {
    private static final String KEY="MS_DIRECT_CHECKOUT";
    private record Selection(Long owner,int id,int qty,String size,String token,long createdAt){}
    private final ShopRepository shop;private final CartService cart;private final OrderService orders;private final CustomerAccountService customers;private final BankTransferService transfers;
    public DirectCheckoutController(ShopRepository shop,CartService cart,OrderService orders,CustomerAccountService customers,BankTransferService transfers){this.shop=shop;this.cart=cart;this.orders=orders;this.customers=customers;this.transfers=transfers;}
    private CartItem item(int id,int qty,String size){
        if(id<=0 || qty<1 || qty>CartService.MAX_QUANTITY)throw new IllegalArgumentException("Số lượng phải từ 1 đến 99");
        Product p=shop.activeById(id).orElseThrow(()->new IllegalArgumentException("Sản phẩm không còn bán"));
        if(p.stock()<qty || p.price()<=0)throw new IllegalArgumentException("Không đủ tồn kho hoặc giá chưa hợp lệ");
        return new CartItem(p,qty,SizeGuide.require(p,size));
    }
    private void populate(Model m,Selection s,CartItem i){m.addAttribute("directPurchase",true);m.addAttribute("directProductId",s.id());m.addAttribute("checkoutToken",s.token());CheckoutSupport.summary(m,List.of(i),transfers);}
    @PostMapping("/bat-dau")
    public String start(@RequestParam int id,@RequestParam(defaultValue="1") int quantity,@RequestParam(defaultValue="") String size,RedirectAttributes r){r.addAttribute("id",id);r.addAttribute("quantity",quantity);r.addAttribute("size",size);return "redirect:/dat-hang/mua-ngay";}
    @GetMapping
    public String show(@RequestParam int id,@RequestParam(defaultValue="1") int quantity,@RequestParam(defaultValue="") String size,HttpSession session,Model m,Authentication auth,RedirectAttributes flash){
        synchronized(session){try{
            CartItem i=item(id,quantity,size);Selection s=new Selection(cart.currentAccountId(),id,quantity,size,UUID.randomUUID().toString(),System.currentTimeMillis());session.setAttribute(KEY,s);m.addAttribute("checkoutForm",CheckoutSupport.prefill(customers,auth));populate(m,s,i);return "checkout";
        }catch(IllegalArgumentException|ArithmeticException ex){flash.addFlashAttribute("error",ex.getMessage());return back(id);}}
    }
    @PostMapping
    public String place(@Valid @ModelAttribute("checkoutForm") CheckoutForm f,BindingResult errors,@RequestParam(required=false) String checkoutToken,HttpSession session,Model m,RedirectAttributes flash){
        synchronized(session){Long owner=cart.currentAccountId();
            if(!(session.getAttribute(KEY) instanceof Selection s)||!Objects.equals(owner,s.owner())||!s.token().equals(checkoutToken)||System.currentTimeMillis()-s.createdAt()>30*60*1000L){flash.addFlashAttribute("error","Phiên mua ngay hết hạn hoặc đã sử dụng. Hãy chọn lại sản phẩm.");return "redirect:/san-pham";}
            try{populate(m,s,item(s.id(),s.qty(),s.size()));if(errors.hasErrors())return "checkout";
                if("CHUYEN_KHOAN".equals(f.getPaymentMethod())&&!transfers.isConfigured()){m.addAttribute("checkoutError","Chuyển khoản chưa sẵn sàng. Vui lòng chọn COD.");return "checkout";}
                OrderReceipt receipt=orders.placeDirect(f,s.id(),s.qty(),s.size(),owner);session.removeAttribute(KEY);return CheckoutSupport.receipt(session,owner,receipt.code());
            }catch(IllegalArgumentException|ArithmeticException ex){flash.addFlashAttribute("error",ex.getMessage());return back(s.id());}
        }
    }
    private String back(int id){return shop.activeById(id).isPresent()?"redirect:/san-pham/"+id:"redirect:/san-pham";}
}
