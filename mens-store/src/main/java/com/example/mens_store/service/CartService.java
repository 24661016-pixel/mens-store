package com.example.mens_store.service;

import jakarta.servlet.http.HttpSession;
import com.example.mens_store.model.*;
import com.example.mens_store.repository.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import java.util.*;

@Service
public class CartService {
    public static final int MAX_QUANTITY=99, MAX_LINES=100;
    private static final String GUEST_KEY="MS_GUEST_SIZED_CART";
    private final CartRepository carts;
    private final ShopRepository products;
    private final CustomerAccountService customers;
    public CartService(CartRepository carts, ShopRepository products, CustomerAccountService customers) {
        this.carts=carts;this.products=products;this.customers=customers;
    }
    public Long currentAccountId() {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth==null || !auth.isAuthenticated() || auth.getAuthorities().stream().noneMatch(a->"ROLE_CUSTOMER".equals(a.getAuthority()))) return null;
        return customers.findAuthenticatedAccount(auth).filter(CustomerAccount::active).map(CustomerAccount::id)
            .orElseThrow(()->new org.springframework.security.access.AccessDeniedException("Phiên tài khoản không hợp lệ"));
    }
    @SuppressWarnings("unchecked")
    private Map<CartKey,Integer> guest(HttpSession session) {
        Object value=session.getAttribute(GUEST_KEY);
        return value instanceof Map<?,?> ? new LinkedHashMap<>((Map<CartKey,Integer>)value) : new LinkedHashMap<>();
    }
    public Map<CartKey,Integer> values(HttpSession session) {
        Long owner=currentAccountId();
        if(owner!=null) return carts.values(owner);
        synchronized(session) {
            Map<CartKey,Integer> lines=guest(session);
            if(lines.keySet().removeIf(key->products.findById(key.productId()).isEmpty()))
                session.setAttribute(GUEST_KEY,new LinkedHashMap<>(lines));
            return lines;
        }
    }
    private void save(HttpSession session,Long owner,Map<CartKey,Integer> before,Map<CartKey,Integer> after) {
        if(owner==null) {session.setAttribute(GUEST_KEY,new LinkedHashMap<>(after));return;}
        for(var key:before.keySet()) if(!after.containsKey(key)) carts.set(owner,key,0);
        for(var e:after.entrySet()) if(!Objects.equals(before.get(e.getKey()),e.getValue())) carts.set(owner,e.getKey(),e.getValue());
    }
    private void mutate(HttpSession session,java.util.function.Consumer<Map<CartKey,Integer>> action) {
        synchronized(session) {
            Long owner=currentAccountId();
            if(owner!=null) carts.lockOwner(owner);
            Map<CartKey,Integer> before=owner==null?guest(session):carts.values(owner);
            Map<CartKey,Integer> after=new LinkedHashMap<>(before);
            action.accept(after); save(session,owner,before,after);
        }
    }
    private void validate(CartKey key, int qty, Map<CartKey,Integer> lines) {
        if(key.productId()<=0 || qty<1 || qty>MAX_QUANTITY) throw new IllegalArgumentException("Số lượng phải từ 1 đến 99");
        if(lines.size()>MAX_LINES) throw new IllegalArgumentException("Giỏ hàng tối đa 100 dòng");
        Product p=products.activeById(key.productId()).orElseThrow(()->new IllegalArgumentException("Sản phẩm đã ngừng bán"));
        SizeGuide.require(p,key.size());
        int total=lines.entrySet().stream().filter(e->e.getKey().productId()==key.productId()).mapToInt(Map.Entry::getValue).sum();
        if(total>p.stock() || total>MAX_QUANTITY) throw new IllegalArgumentException("Tổng số lượng các size vượt giới hạn hoặc tồn kho của "+p.name());
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void add(HttpSession session,int id,String size,int quantity) {
        if(quantity<1 || quantity>MAX_QUANTITY) throw new IllegalArgumentException("Số lượng phải từ 1 đến 99");
        CartKey key=new CartKey(id,size);
        mutate(session, lines->{int next=Math.addExact(lines.getOrDefault(key,0),quantity);lines.put(key,next);validate(key,next,lines);});
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void change(HttpSession session,int id,String size,int qty) {
        if(qty<0 || qty>MAX_QUANTITY) throw new IllegalArgumentException("Số lượng không hợp lệ");
        CartKey key=new CartKey(id,size);
        mutate(session,lines->{if(!lines.containsKey(key)) throw new IllegalArgumentException("Dòng sản phẩm không còn trong giỏ");
            if(qty==0) lines.remove(key);else {lines.put(key,qty);validate(key,qty,lines);}});
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void changeSize(HttpSession session,int id,String oldSize,String newSize) {
        CartKey from=new CartKey(id,oldSize),to=new CartKey(id,newSize);
        mutate(session,lines->{Integer qty=lines.remove(from);if(qty==null) throw new IllegalArgumentException("Dòng sản phẩm không còn trong giỏ");
            int next=Math.addExact(lines.getOrDefault(to,0),qty);lines.put(to,next);validate(to,next,lines);});
    }
    public boolean isVisible(int id){return products.activeById(id).isPresent();}
    public List<CartItem> items(HttpSession session){return items(values(session));}
    public List<CartItem> items(Map<CartKey,Integer> values){
        List<CartItem> out=new ArrayList<>();
        values.forEach((key,qty)->products.findById(key.productId()).ifPresent(p->out.add(new CartItem(p,qty,key.size()))));return out;
    }
    public long total(HttpSession session){return items(session).stream().mapToLong(CartItem::subtotal).reduce(0,Math::addExact);}
    public int count(HttpSession session){return values(session).values().stream().mapToInt(Integer::intValue).sum();}
    public void clearGuest(HttpSession session){synchronized(session){session.removeAttribute(GUEST_KEY);}}
}
