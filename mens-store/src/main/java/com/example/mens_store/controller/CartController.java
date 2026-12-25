package com.example.mens_store.controller;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.example.mens_store.service.CartService;

@Controller
public class CartController {
    private final CartService cart;
    public CartController(CartService cart){this.cart=cart;}
    @GetMapping("/gio-hang")
    public String show(Model m,HttpSession session){
        var items=cart.items(session);m.addAttribute("items",items);
        m.addAttribute("visibleCartProductIds",items.stream().map(i->i.product().id()).filter(cart::isVisible).collect(java.util.stream.Collectors.toSet()));
        m.addAttribute("total",items.stream().mapToLong(i->i.subtotal()).reduce(0,Math::addExact));return "cart";
    }
    @PostMapping("/gio-hang/them")
    public String add(@RequestParam int id,@RequestParam(defaultValue="1") int quantity,@RequestParam(defaultValue="") String size,
            @RequestParam(defaultValue="false") boolean stayOnDetail,HttpSession session,RedirectAttributes flash){
        try{cart.add(session,id,size,quantity);flash.addFlashAttribute("message","Đã thêm đúng size vào giỏ hàng.");}
        catch(IllegalArgumentException|ArithmeticException ex){flash.addFlashAttribute("error",ex.getMessage());return cart.isVisible(id)?"redirect:/san-pham/"+id:"redirect:/gio-hang";}
        return stayOnDetail&&cart.isVisible(id)?"redirect:/san-pham/"+id:"redirect:/gio-hang";
    }
    @PostMapping("/gio-hang/cap-nhat")
    public String update(@RequestParam int id,@RequestParam int quantity,@RequestParam(defaultValue="") String size,HttpSession session,RedirectAttributes flash){
        try{cart.change(session,id,size,quantity);flash.addFlashAttribute("message","Đã cập nhật giỏ hàng");}
        catch(IllegalArgumentException|ArithmeticException ex){flash.addFlashAttribute("error",ex.getMessage());}return "redirect:/gio-hang";
    }
    @PostMapping("/gio-hang/xoa")
    public String delete(@RequestParam int id,@RequestParam(defaultValue="") String size,HttpSession session,RedirectAttributes flash){return update(id,0,size,session,flash);}
    @PostMapping("/gio-hang/chon-size")
    public String size(@RequestParam int id,@RequestParam(defaultValue="") String oldSize,@RequestParam String newSize,HttpSession session,RedirectAttributes flash){
        try{cart.changeSize(session,id,oldSize,newSize);flash.addFlashAttribute("message","Đã cập nhật size");}
        catch(IllegalArgumentException|ArithmeticException ex){flash.addFlashAttribute("error",ex.getMessage());}return "redirect:/gio-hang";
    }
}
