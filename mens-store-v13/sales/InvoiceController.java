package com.example.mens_store.controller;

import com.example.mens_store.service.MensCustomerCare;
import com.example.mens_store.service.ReturnItems;
import jakarta.servlet.http.HttpServletResponse;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Controller
@Transactional(readOnly=true)
public class InvoiceController {
    private final JdbcTemplate db;
    private final MensCustomerCare care;
    private final ReturnItems items;
    public InvoiceController(JdbcTemplate db,MensCustomerCare care,ReturnItems items) {this.db=db;this.care=care;this.items=items;}

    public record Line(String name,String size,int quantity,long price,long amount) {
        public String label(){return name+(size==null||size.isBlank()||"DEFAULT".equals(size)?"":" · "+size);}
    }
    public record Bill(long id,String code,String recipient,String address,LocalDateTime ordered,
                       LocalDateTime delivered,LocalDateTime paid,String method,long shipping,long total,
                       long refunded,LocalDateTime refundTime,String refundMethod) {
        public String at(LocalDateTime time){
            return time==null?"Chưa ghi nhận":time.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
        }
    }
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND);}
    public boolean available(String code){
        return Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM don_hang WHERE ma_don_hang=?
              AND trang_thai_thanh_toan='DA_THANH_TOAN' AND trang_thai<>'DA_HUY')
            """,Boolean.class,code));
    }
    @GetMapping("/quan-tri/hoa-don/{code}")
    public String admin(@PathVariable String code,Authentication auth,Model m,HttpServletResponse response){
        if(auth==null || auth.getAuthorities().stream().noneMatch(a->"ROLE_ADMIN".equals(a.getAuthority())))throw missing();
        m.addAttribute("guestBill",false);
        return invoice(code,null,true,m,response);
    }

    @GetMapping("/tai-khoan/don-hang/{code}/hoa-don")
    public String customer(@PathVariable String code,Authentication auth,Model m,HttpServletResponse response){
        return owned(code,MensCustomerCare.account(auth),null,m,response);
    }
    @GetMapping("/theo-doi/{code}/{key}/hoa-don")
    public String guest(@PathVariable String code,@PathVariable String key,Model m,HttpServletResponse response){
        return owned(code,null,key,m,response);
    }
    private String owned(String code,Long account,String key,Model m,HttpServletResponse response){
        try {
            var order=care.view(code,account,key);
            m.addAttribute("guestBill",key!=null);
            return invoice(order.code(),order.id(),false,m,response);
        }catch(IllegalArgumentException|AccessDeniedException e){throw missing();}
    }
    private String invoice(String code,Long authorizedId,boolean admin,Model m,HttpServletResponse response) {
        response.setHeader("Cache-Control","private, no-store");
        response.setHeader("Referrer-Policy","no-referrer");
        response.setHeader("X-Robots-Tag","noindex, nofollow");
        var b=db.query("""
            SELECT d.don_hang_id,d.ma_don_hang,d.ten_nguoi_nhan,d.dia_chi_giao_hang,d.thoi_gian_dat,
              (SELECT MAX(e.happened_at) FROM mens_order_events e WHERE e.order_id=d.don_hang_id AND e.event_type='HOAN_TAT'),
              d.thoi_gian_thanh_toan,d.phuong_thuc_thanh_toan,d.phi_giao_hang,d.tong_tien,
              COALESCE(f.amount,0),f.refunded_at,f.method
            FROM don_hang d LEFT JOIN ms_order_refunds f ON f.order_id=d.don_hang_id
            WHERE d.ma_don_hang=? AND d.trang_thai_thanh_toan='DA_THANH_TOAN' AND d.trang_thai<>'DA_HUY'
            """,(r,n)->new Bill(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getObject(5,LocalDateTime.class),
                    r.getObject(6,LocalDateTime.class),r.getObject(7,LocalDateTime.class),
                    "COD".equals(r.getString(8))?"Tiền mặt (COD)":"Chuyển khoản",r.getLong(9),r.getLong(10),
                    r.getLong(11),r.getObject(12,LocalDateTime.class),"CASH".equals(r.getString(13))?"Tiền mặt":"Chuyển khoản"),
                    code).stream().findFirst().orElseThrow(InvoiceController::missing);
        if(!admin && !Long.valueOf(b.id()).equals(authorizedId))throw missing();
        List<Line> lines=db.query("""
            SELECT ten_san_pham,l.kich_co,so_luong,don_gia,thanh_tien
            FROM chi_tiet_don_hang l WHERE don_hang_id=? ORDER BY chi_tiet_don_hang_id
            """,(r,n)->new Line(r.getString(1),r.getString(2),r.getInt(3),r.getLong(4),r.getLong(5)),b.id());
        long goods=lines.stream().mapToLong(Line::amount).sum();
        m.addAttribute("bill",b);
        m.addAttribute("lines",lines);
        m.addAttribute("goods",goods);
        m.addAttribute("adjustment",b.total()-goods-b.shipping());
        m.addAttribute("adminBill",admin);
        if(b.refunded()>0) m.addAttribute("returned",items.forOrder(b.id()));
        return "mens/invoice";
    }
}
