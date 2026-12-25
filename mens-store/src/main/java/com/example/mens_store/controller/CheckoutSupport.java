package com.example.mens_store.controller;

import jakarta.servlet.http.HttpSession;
import com.example.mens_store.model.*;
import com.example.mens_store.service.*;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import java.util.*;

/** Guest order codes can be used only within the session that actually placed the order. */
final class CheckoutSupport {
    private static final String RECEIPTS="MS_GUEST_RECEIPTS";
    private CheckoutSupport(){}
    static CheckoutForm prefill(CustomerAccountService customers,Authentication auth){
        CheckoutForm f=new CheckoutForm();
        if(auth!=null && auth.isAuthenticated() && auth.getAuthorities().stream().anyMatch(a->"ROLE_CUSTOMER".equals(a.getAuthority())))
            customers.findAuthenticatedAccount(auth).filter(CustomerAccount::active).ifPresent(a->{f.setFullName(a.fullName());f.setPhone(a.phone());f.setEmail(a.email());f.setAddress(a.address());});
        return f;
    }
    static void summary(Model m,List<CartItem> items,BankTransferService transfers){
        m.addAttribute("items",items);m.addAttribute("total",items.stream().mapToLong(CartItem::subtotal).reduce(0,Math::addExact));
        m.addAttribute("transferConfigured",transfers.isConfigured());m.addAttribute("bankAccount",transfers.getBankAccount());m.addAttribute("bankName",transfers.getBankName());
    }
    static String receipt(HttpSession session,Long owner,String code){
        if(owner!=null)return "redirect:/tai-khoan/don-hang/"+code;
        synchronized(session){
            LinkedHashSet<String> codes=new LinkedHashSet<>();
            if(session.getAttribute(RECEIPTS) instanceof Set<?> old) for(Object v:old)if(v instanceof String s)codes.add(s);
            codes.add(code);while(codes.size()>20)codes.remove(codes.iterator().next());session.setAttribute(RECEIPTS,codes);
        }
        return "redirect:/dat-hang/khach/"+code;
    }
    static boolean owns(HttpSession session,String code){
        synchronized(session){return session.getAttribute(RECEIPTS) instanceof Set<?> codes && codes.contains(code);}
    }
}
