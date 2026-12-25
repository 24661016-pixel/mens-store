package com.example.mens_store.service;

import com.example.mens_store.model.*;
import com.example.mens_store.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.Map;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DirectOrderTest {
    private OrderRepository orders;
    private ShopRepository shop;
    private CartRepository carts;
    private OrderService service;
    private CheckoutForm form;
    @BeforeEach void setUp() {
        orders = mock(OrderRepository.class); shop = mock(ShopRepository.class);
        carts = mock(CartRepository.class);
        CustomerAccountService customers = mock(CustomerAccountService.class);
        var auth = UsernamePasswordAuthenticationToken.authenticated("test", null,
                AuthorityUtils.createAuthorityList("ROLE_CUSTOMER"));
        SecurityContextHolder.getContext().setAuthentication(auth);
        when(customers.findAuthenticatedAccount(auth)).thenReturn(Optional.of(
                new CustomerAccount(42L, "Test Buyer", "test@example.com", "0901234567", "hash", true,
                        null, "Test address", null, 0)));
        service = new OrderService(orders, shop, carts, customers);
        form = new CheckoutForm(); form.setFullName("Test Buyer"); form.setPhone("0901234567");
        form.setAddress("Test address"); form.setPaymentMethod("COD");
        when(shop.activeById(7)).thenReturn(Optional.of(new Product(7,"SKU7","Hoodie",1,"Ao khoac","","","img",489000L,5,false,true)));
        when(orders.insertCustomer(form)).thenReturn(11L);
        long[] insertedTotal={0L};
        doAnswer(call->{ insertedTotal[0]=call.getArgument(3,Long.class); return 22L; })
            .when(orders).insertOrder(eq(11L),anyString(),eq(form),anyLong(),eq("COD"),nullable(Long.class));
        when(orders.totalDue(22L)).thenAnswer(call->insertedTotal[0]);
        when(orders.decrementStock(eq(7), anyInt())).thenReturn(true);
    }
    @AfterEach void clearAuth() { SecurityContextHolder.clearContext(); }
    @Test void directPurchaseNeverReadsOrClearsCart() {
        OrderReceipt receipt = service.placeDirect(form,7,2,"M",42L);
        assertEquals(978000L, receipt.total());
        verify(orders).insertLine(22L,7,"Hoodie",2,489000L,978000L,"M");
        verify(carts,never()).values(anyLong());
        verify(carts,never()).clear(anyLong());
    }
    @Test void previousCartCheckoutStillClearsCart() {
        when(carts.values(42L)).thenReturn(Map.of(new CartKey(7,"M"),1));
        service.place(form, Map.of(new CartKey(7,"M"),1), 42L);
        verify(orders).insertLine(22L,7,"Hoodie",1,489000L,489000L,"M");
        verify(carts).clear(42L);
    }
    @Test void stockFailureDoesNotCreateOrder() {
        assertThrows(IllegalArgumentException.class,()->service.placeDirect(form,7,6,"M",42L));
        verify(orders,never()).insertCustomer(any());
        verify(carts,never()).clear(anyLong());
    }
    @Test void guestCanBuyWithoutAnAccountAndSizeIsStored() {
        SecurityContextHolder.clearContext();

        assertEquals(489000L,service.placeDirect(form,7,1,"XL",null).total());
        verify(orders).insertLine(22L,7,"Hoodie",1,489000L,489000L,"XL");
        verifyNoInteractions(carts);
    }
    @Test void guestCannotPlaceAnOrderForSomeoneElse() {
        SecurityContextHolder.clearContext();
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->service.placeDirect(form,7,1,"L",42L));
        verifyNoInteractions(carts);
    }
    @Test void twoSizesShareTheSameStockAndAreSavedSeparately() {
        SecurityContextHolder.clearContext();

        assertEquals(1467000L,service.place(form,Map.of(new CartKey(7,"M"),1,new CartKey(7,"L"),2),null).total());
        verify(orders).decrementStock(7,3);
        verify(orders).insertLine(22L,7,"Hoodie",1,489000L,489000L,"M");
        verify(orders).insertLine(22L,7,"Hoodie",2,489000L,978000L,"L");
        verifyNoInteractions(carts);
    }
    @Test void rejectInvalidSizeBeforeOrderCreation() {
        assertThrows(IllegalArgumentException.class,()->service.placeDirect(form,7,1,"36",42L));
        verify(orders,never()).insertCustomer(any());
    }
    @Test void rejectTotalQuantityAcrossSizesAboveStock() {
        SecurityContextHolder.clearContext();
        assertThrows(IllegalArgumentException.class,()->service.place(form,Map.of(new CartKey(7,"M"),3,new CartKey(7,"L"),3),null));
        verify(orders,never()).insertCustomer(any());
    }
}
