package com.example.mens_store.service;

import com.example.mens_store.config.CustomerPrincipal;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import org.mockito.ArgumentCaptor;

class ContactCodesTest {
    private final Clock clock=mock(Clock.class);
    private final CustomerPrincipal actor=mock(CustomerPrincipal.class);
    private final ContactMail mail=mock(ContactMail.class);
    private final String target="new@example.org";
    private final ContactCodes codes=new ContactCodes(new BCryptPasswordEncoder(4),clock);
    private String send(){
        var pin=ArgumentCaptor.forClass(String.class);
        when(mail.code(eq(target),pin.capture())).thenReturn(true);
        codes.send(actor,"A",target,false,mail);
        return pin.getValue();
    }
    @Test void validForOneSessionAndOneChange(){
        String pin=send();
        assertTrue(pin.matches("[0-9]{6}"));
        assertThrows(ContactCodes.Invalid.class,()->codes.consume(actor,"B",pin));
        assertEquals(target,codes.consume(actor,"A",pin));
        assertThrows(ContactCodes.Invalid.class,()->codes.consume(actor,"A",pin));
    }
    @Test void expiresAndCannotResendTooSoon(){
        String pin=send();
        when(clock.millis()).thenReturn(59000L);
        assertThrows(ContactCodes.Invalid.class,()->codes.send(actor,"A",target,true,mail));
        when(clock.millis()).thenReturn(600000L);
        assertThrows(ContactCodes.Invalid.class,()->codes.consume(actor,"A",pin));
    }
    @Test void fiveWrongCodesLockThisChallenge(){
        String pin=send();
        for(int i=0;i<5;i++)assertThrows(ContactCodes.Invalid.class,()->codes.consume(actor,"A","invalid"));
        assertThrows(ContactCodes.Invalid.class,()->codes.consume(actor,"A",pin));
    }
    @Test void failedDeliveryClearsChallenge(){
        assertThrows(ContactCodes.Invalid.class,()->codes.send(actor,"A",target,false,mail));
        assertNull(codes.target(actor,"A"));
    }
    @Test void localMobileNumberAndInternationalPrefix(){
        assertEquals("0912345678",ContactChangeService.phone("+84 912 345 678"));
        assertEquals("0912345678",ContactChangeService.phone("0912-345-678"));
        assertThrows(ContactCodes.Invalid.class,()->ContactChangeService.phone("123"));
    }
}
