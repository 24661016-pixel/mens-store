package com.example.mens_store.service;

import com.example.mens_store.model.CustomerAccount;
import com.example.mens_store.model.ResetPasswordForm;
import com.example.mens_store.repository.CustomerAccountRepository;
import com.example.mens_store.repository.PasswordResetRepository;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PasswordResetServiceTest {
    private final CustomerAccountRepository accounts=mock(CustomerAccountRepository.class);
    private final PasswordResetRepository records=mock(PasswordResetRepository.class);
    private final PasswordResetMailer mail=mock(PasswordResetMailer.class);
    private final PasswordEncoder encoder=mock(PasswordEncoder.class);
    private final Clock clock=mock(Clock.class);
    private PasswordResetService service;
    private final String address="customer@example.com";
    private final LocalDateTime time=LocalDateTime.of(2026,9,20,0,0);
    private long offset=0;
    private String code,digest;
    private final ResetPasswordForm form=new ResetPasswordForm();

    @BeforeEach void init(){
        var tx=mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenAnswer(i->new SimpleTransactionStatus());
        when(clock.instant()).thenAnswer(i->time.toInstant(ZoneOffset.UTC).plusMillis(offset));
        when(clock.millis()).thenAnswer(i->offset);
        var user=new CustomerAccount(42L,"A",address,"","",true,time,"",null,2);
        when(accounts.findByEmail(address)).thenReturn(Optional.of(user));
        when(accounts.lockById(42L)).thenReturn(Optional.of(user));
        when(mail.ready()).thenReturn(true);
        when(encoder.encode(any())).thenReturn("encoded");
        form.setPassword("Test-Only8!");
        form.setConfirmPassword(form.getPassword());
        service=new PasswordResetService(accounts,records,mail,encoder,new PasswordResetRateLimiter(clock),tx,clock);
    }
    private PasswordResetService.Ticket issue(){
        var t=service.request(address,"local");
        var pin=ArgumentCaptor.forClass(String.class);
        var key=ArgumentCaptor.forClass(String.class);
        verify(mail).send(eq(address),pin.capture(),eq(10),any());
        verify(records).insert(eq(42L),key.capture(),eq(time.plusMinutes(10)),eq(time));
        code=pin.getValue();
        digest=key.getValue();
        assertTrue(code.matches("[0-9]{6}"));
        assertTrue(digest.matches("[a-f0-9]{64}"));
        when(records.isUsable(eq(digest),any())).thenReturn(true);
        when(records.accountId(digest)).thenReturn(Optional.of(42L));
        return t;
    }
    @Test void requiresEmailVerificationAndAllowsExactlyOneChange(){
        var t=issue();
        assertThrows(PasswordResetService.Problem.class,()->service.reset(t,form));
        service.verify(t,code);
        assertTrue(t.verified());
        when(records.consume(digest,42L,time)).thenReturn(1);
        when(accounts.updatePassword(42L,"encoded")).thenReturn(true);
        service.reset(t,form);
        assertThrows(PasswordResetService.Problem.class,()->service.reset(t,form));
        verify(accounts,times(1)).updatePassword(42L,"encoded");
        assertFalse(service.live(t));
    }
    @Test void rejectsAfterFiveFailures(){
        var t=issue();
        String wrong=code.equals("000000")?"111111":"000000";
        for(int i=0;i<5;i++)assertThrows(PasswordResetService.Problem.class,()->service.verify(t,wrong));
        assertThrows(PasswordResetService.Problem.class,()->service.verify(t,code));
        assertFalse(service.live(t));
    }
    @Test void cannotUseARevokedGrant(){
        var t=issue();
        service.verify(t,code);
        when(records.consume(digest,42L,time)).thenReturn(0);
        assertThrows(PasswordResetService.Problem.class,()->service.reset(t,form));
        verify(accounts,never()).updatePassword(anyLong(),any());
    }
    @Test void expiresAtTenMinutesEvenAfterVerification(){
        var t=issue();
        service.verify(t,code);
        offset=600000;
        assertThrows(PasswordResetService.Problem.class,()->service.reset(t,form));
        assertFalse(service.live(t));
    }
    @Test void resendHasCooldownAndPerAddressLimit(){
        var t=issue();
        offset=59999;
        assertEquals(1,service.waitSeconds(t));
        assertThrows(PasswordResetService.Problem.class,()->service.resend(t,"elsewhere"));
        offset=60000;
        var second=service.resend(t,"local");
        offset+=60000;
        var third=service.resend(second,"local");
        offset+=60000;
        assertThrows(PasswordResetService.Problem.class,()->service.resend(third,"other"));
        verify(records,times(3)).invalidateAll(eq(42L),any());
    }
    @Test void noDeliveryForUnknownOrUnconfigured(){
        var ticket=service.request("unknown@example.com","local");
        assertTrue(service.live(ticket));
        assertThrows(PasswordResetService.Problem.class,()->service.verify(ticket,"012345"));
        when(mail.ready()).thenReturn(false);
        assertThrows(PasswordResetService.Problem.class,()->service.request(address,"local"));
        verify(mail,never()).send(any(),any(),anyInt(),any());
        verify(records,never()).insert(anyLong(),any(),any(),any());
    }
    @Test void aFailedDeliveryRevokesOnlyItsOwnCode(){
        issue();
        var failure=ArgumentCaptor.forClass(Runnable.class);
        verify(mail).send(eq(address),any(),eq(10),failure.capture());
        failure.getValue().run();
        verify(records).deleteHash(digest);
    }
}
