package com.example.mens_store.controller;

import com.example.mens_store.service.MensCustomerCare;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class MensCustomerCareController {
    private final MensCustomerCare care;
    public MensCustomerCareController(MensCustomerCare care){this.care=care;}

    private static void privatePage(HttpServletResponse response){
        response.setHeader("Cache-Control","private,no-store");
        response.setHeader("Referrer-Policy","no-referrer");
        response.setHeader("X-Robots-Tag","noindex, nofollow");
    }
    private String page(String code, String token, Long accountId, Model model,HttpServletResponse response){
        privatePage(response);
        try {
            var order=care.view(code,accountId,token);
            model.addAttribute("careOrder",order);
            model.addAttribute("careProducts",care.products(order.id()));
            model.addAttribute("careRequests",care.requests(order.id()));
            model.addAttribute("canCancel","CHO_XAC_NHAN".equals(order.status()));
            model.addAttribute("canReturn",care.canReturn(order));
            model.addAttribute("cancelReasons",care.cancelReasons());
            model.addAttribute("returnReasons",care.returnReasons());
            model.addAttribute("careToken",token);
            model.addAttribute("guestCare",token!=null);
            model.addAttribute("orderStatusText",com.example.mens_store.service.MensCommerce.label(order.status()));
            return "mens/customer-care";
        } catch (org.springframework.security.access.AccessDeniedException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
    @GetMapping("/tai-khoan/don-hang/{code}/cham-soc")
    public String customer(@PathVariable String code,Authentication auth,Model model,HttpServletResponse response){
        Long account=MensCustomerCare.account(auth);
        if(account==null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return page(code,null,account,model,response);
    }
    @GetMapping("/theo-doi/{code}/{key}/cham-soc")
    public String guest(@PathVariable String code,@PathVariable String key,Model model,HttpServletResponse response){
        return page(code,key,null,model,response);
    }
    private String redirect(String code,String token){
        return token==null?"redirect:/tai-khoan/don-hang/"+code+"/cham-soc"
            :"redirect:/theo-doi/"+code+"/"+token+"/cham-soc";
    }
    private String handle(String code,String token,Authentication auth,RedirectAttributes flash,
                          String operation,String reason,String details,long productId,int rating){
        try {
            Long account=token==null?MensCustomerCare.account(auth):null;
            if(token==null && account==null) throw new IllegalArgumentException("Vui lòng đăng nhập");
            switch(operation){
                case "cancel" -> care.cancel(code,account,token,reason,details);
                case "return" -> care.requestReturn(code,account,token,reason,details);
                case "review" -> care.review(code,account,token,productId,rating,details);
                default -> throw new IllegalArgumentException("Thao tác không hợp lệ");
            }
            flash.addFlashAttribute("message",switch(operation){
                case "cancel" -> "Đơn chờ xác nhận đã được hủy";
                case "return" -> "Đã ghi nhận yêu cầu trả hàng. Cửa hàng sẽ kiểm tra";
                default -> "Đánh giá đã được gửi, đang chờ duyệt";
            });
        } catch (IllegalArgumentException | org.springframework.security.access.AccessDeniedException
                 | org.springframework.dao.DataIntegrityViolationException ex) {
            flash.addFlashAttribute("error",ex instanceof org.springframework.dao.DataIntegrityViolationException
                ?"Yêu cầu hoặc đánh giá này đã được gửi trước đó":ex.getMessage());
        }
        return redirect(code,token);
    }
    @PostMapping("/tai-khoan/don-hang/{code}/cham-soc/{operation}")
    public String customerPost(@PathVariable String code,@PathVariable String operation,Authentication auth,
             @RequestParam(required=false) String reason,@RequestParam(required=false) String details,
             @RequestParam(name="productId",defaultValue="0") long productId,
             @RequestParam(name="rating",defaultValue="0") int rating,RedirectAttributes flash){
        return handle(code,null,auth,flash,operation,reason,details,productId,rating);
    }
    @PostMapping("/theo-doi/{code}/{key}/cham-soc/{operation}")
    public String guestPost(@PathVariable String code,@PathVariable String key,@PathVariable String operation,
             @RequestParam(required=false) String reason,@RequestParam(required=false) String details,
             @RequestParam(name="productId",defaultValue="0") long productId,
             @RequestParam(name="rating",defaultValue="0") int rating,RedirectAttributes flash){
        return handle(code,key,null,flash,operation,reason,details,productId,rating);
    }
}
