
package com.example.mens_store.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

import com.example.mens_store.model.CartItem;
import com.example.mens_store.model.CartKey;
import com.example.mens_store.model.SizeGuide;
import com.example.mens_store.model.CheckoutForm;
import com.example.mens_store.model.OrderReceipt;
import com.example.mens_store.model.Product;
import com.example.mens_store.repository.OrderRepository;
import com.example.mens_store.repository.CartRepository;
import com.example.mens_store.repository.ShopRepository;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orders;
    private final ShopRepository products;
    private final CartRepository carts;
    private final CustomerAccountService customers;

    public OrderService(
            OrderRepository orders,
            ShopRepository products, CartRepository carts, CustomerAccountService customers) {
        this.orders = orders;
        this.products = products;
        this.carts = carts;
        this.customers = customers;
    }

    /** A direct purchase must never read or clear saved cart rows. */
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public OrderReceipt placeDirect(CheckoutForm form, int productId, int quantity, String size, Long accountId) {
        return placeInternal(form, Map.of(new CartKey(productId,size),quantity),accountId,false);
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public OrderReceipt place(CheckoutForm form, Map<CartKey,Integer> expected, Long accountId) {
        return placeInternal(form,expected,accountId,true);
    }
    private OrderReceipt placeInternal(CheckoutForm form, Map<CartKey,Integer> lines, Long accountId, boolean fromCart) {
        var auth=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        boolean customer=auth!=null && auth.isAuthenticated() && auth.getAuthorities().stream().anyMatch(a->"ROLE_CUSTOMER".equals(a.getAuthority()));
        if(customer) {
            long actual=customers.findAuthenticatedAccount(auth).filter(a->a.active()).orElseThrow(()->new org.springframework.security.access.AccessDeniedException("Phiên tài khoản không hợp lệ")).id();
            if(accountId==null || actual!=accountId) throw new org.springframework.security.access.AccessDeniedException("Không thể đặt hàng cho tài khoản khác");
            carts.lockOwner(accountId);
            if(fromCart && !carts.values(accountId).equals(lines)) throw new IllegalArgumentException("Giỏ hàng đã thay đổi. Hãy mở lại giỏ hàng trước khi đặt.");
        } else if(accountId!=null) throw new org.springframework.security.access.AccessDeniedException("Không thể đặt hàng cho tài khoản khác");
        if(lines==null || lines.isEmpty() || lines.size()>CartService.MAX_LINES) throw new IllegalArgumentException("Giỏ hàng trống hoặc quá nhiều dòng");
        String payment=form.getPaymentMethod();
        if(!"COD".equals(payment) && !"CHUYEN_KHOAN".equals(payment)) throw new IllegalArgumentException("Phương thức thanh toán không hợp lệ");
        Map<Integer,Integer> quantities=new java.util.TreeMap<>();
        for(var entry:lines.entrySet()) {
            int qty=entry.getValue();
            if(entry.getKey().productId()<=0 || qty<1 || qty>CartService.MAX_QUANTITY) throw new IllegalArgumentException("Số lượng không hợp lệ");
            quantities.merge(entry.getKey().productId(),qty,Math::addExact);
        }
        Map<Integer,Product> validated=new java.util.HashMap<>();
        for(var entry:quantities.entrySet()) {
            Product p=products.activeById(entry.getKey()).orElseThrow(()->new IllegalArgumentException("Có sản phẩm đã ngừng bán"));
            if(p.price()<=0 || entry.getValue()>p.stock() || entry.getValue()>CartService.MAX_QUANTITY) throw new IllegalArgumentException("Không đủ hàng: "+p.name());
            validated.put(p.id(),p);
        }
        long total=0;
        List<CartItem> snapshot=new ArrayList<>();
        for(var entry:lines.entrySet()) {
            Product p=validated.get(entry.getKey().productId());
            String size=SizeGuide.require(p,entry.getKey().size());
            CartItem item=new CartItem(p,entry.getValue(),size);
            total=Math.addExact(total,item.subtotal()); snapshot.add(item);
        }
        if(total<=0 || total>999_999_999_999L) throw new IllegalArgumentException("Tổng giá trị đơn hàng không hợp lệ");
        // Conditional updates remain in one transaction, one stock decrement per product (all sizes).
        for(var entry:quantities.entrySet()) if(!orders.decrementStock(entry.getKey(),entry.getValue()))
            throw new IllegalArgumentException("Tồn kho vừa thay đổi: "+validated.get(entry.getKey()).name());
        long customerId=orders.insertCustomer(form);
        String code="MS"+LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).format(DateTimeFormatter.ofPattern("yyMMddHHmmss"))+UUID.randomUUID().toString().substring(0,8).toUpperCase();
        long order=orders.insertOrder(customerId,code,form,total,payment,accountId);
        for(CartItem line:snapshot) orders.insertLine(order,line.product().id(),line.product().name(),line.quantity(),line.product().price(),line.subtotal(),line.size());
        if(fromCart && accountId!=null) carts.clear(accountId);
        return new OrderReceipt(code, orders.totalDue(order), payment);
    }

    // Admin xác nhận đã nhận được tiền chuyển khoản
    @Transactional
    public void confirmTransferPayment(
            long orderId,
            String transactionCode) {

        if (orderId <= 0) {
            throw new IllegalArgumentException(
                "Mã đơn hàng không hợp lệ"
            );
        }

        if (transactionCode != null) {
            transactionCode = transactionCode.trim();

            if (transactionCode.isEmpty()) {
                transactionCode = null;
            }

            if (transactionCode != null
                    && transactionCode.length() > 100) {
                throw new IllegalArgumentException(
                    "Mã giao dịch không được vượt quá 100 ký tự"
                );
            }
        }

        int updated = orders.confirmTransferPayment(
            orderId,
            transactionCode
        );

        if (updated != 1) {
            throw new IllegalArgumentException(
                "Không thể xác nhận thanh toán. "
                + "Đơn hàng không phải chuyển khoản "
                + "hoặc đã được xử lý trước đó."
            );
        }
    }

    // Cập nhật trạng thái xử lý đơn hàng
    @Transactional
    public void changeStatus(long orderId, String requested) {

        String current = orders.lockStatus(orderId);

        List<String> allowed = switch (current) {
            case "CHO_XAC_NHAN" ->
                List.of("DA_XAC_NHAN", "DA_HUY");

            case "DA_XAC_NHAN" ->
                List.of("DANG_GIAO", "DA_HUY");

            case "DANG_GIAO" ->
                List.of("HOAN_TAT");

            default -> List.of();
        };

        if (!allowed.contains(requested)) {
            throw new IllegalArgumentException(
                "Không thể chuyển từ "
                + current
                + " sang "
                + requested
            );
        }

        // Đơn chuyển khoản phải được xác nhận thanh toán
        // trước khi admin xác nhận xử lý đơn hàng.
        if ("DA_XAC_NHAN".equals(requested)
                && orders.isTransferPaymentPending(orderId)) {
            throw new IllegalArgumentException(
                "Đơn hàng chưa được xác nhận thanh toán chuyển khoản"
            );
        }

        if ("DA_HUY".equals(requested)) {
            orders.restock(orderId);
        }

        orders.updateStatus(orderId, requested);
    }
}
