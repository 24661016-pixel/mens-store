package com.example.mens_store.service;

import com.example.mens_store.model.AccountValidationException;
import com.example.mens_store.model.ResetPasswordForm;
import com.example.mens_store.repository.CustomerAccountRepository;
import com.example.mens_store.repository.PasswordResetRepository;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PasswordResetService {
    public static final int MINUTES=10;
    static final long LIFETIME=Duration.ofMinutes(MINUTES).toMillis();
    static final long COOLDOWN=60000;
    private final CustomerAccountRepository accounts;
    private final PasswordResetRepository resets;
    private final PasswordResetMailer mailer;
    private final PasswordEncoder encoder;
    private final PasswordResetRateLimiter limiter;
    private final TransactionTemplate tx;
    private final SecureRandom random=new SecureRandom();
    private final Clock clock;

    @Autowired
    public PasswordResetService(CustomerAccountRepository accounts, PasswordResetRepository resets,
            PasswordResetMailer mailer, PasswordEncoder encoder, PasswordResetRateLimiter limiter,
            PlatformTransactionManager transactions) {
        this(accounts,resets,mailer,encoder,limiter,transactions,Clock.systemUTC());
    }
    PasswordResetService(CustomerAccountRepository accounts, PasswordResetRepository resets,
            PasswordResetMailer mailer, PasswordEncoder encoder, PasswordResetRateLimiter limiter,
            PlatformTransactionManager transactions, Clock clock) {
        this.accounts=accounts;
        this.resets=resets;
        this.mailer=mailer;
        this.encoder=encoder;
        this.limiter=limiter;
        this.tx=new TransactionTemplate(transactions);
        this.clock=clock;
    }

    // Only the initiating server-side session holds this nonce. Never bind a Ticket from HTTP fields.
    public static final class Ticket implements Serializable {
        private static final long serialVersionUID=1L;
        private final String email,nonce;
        private final long issued;
        private int tries=5;
        private String grant;
        private Ticket(String email,String nonce,long issued){
            this.email=email;
            this.nonce=nonce;
            this.issued=issued;
        }
        public String masked(){
            int split=email.lastIndexOf('@');
            return email.substring(0,1)+"•••"+email.substring(split);
        }
        public synchronized boolean verified(){return grant!=null;}
    }

    private LocalDateTime now(){return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);}
    public boolean isMailConfigured(){return mailer.ready();}
    public boolean live(Ticket ticket){
        if(ticket==null)return false;
        synchronized(ticket){
            return ticket.tries>0 && clock.millis()<ticket.issued+LIFETIME;
        }
    }
    public int waitSeconds(Ticket ticket){
        return (int)Math.max(0,(ticket.issued+COOLDOWN-clock.millis()+999)/1000);
    }
    public static class Problem extends IllegalArgumentException {
        Problem(String text){super(text);}
    }
    private static Problem expired(){
        return new Problem("Mã không còn hiệu lực. Vui lòng yêu cầu mã mới.");
    }
    private static String hash(String input){
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }

    public Ticket resend(Ticket previous,String ip){
        if(!live(previous) || previous.verified())throw expired();
        return request(previous.email,ip);
    }
    public Ticket request(String address,String ip){
        if(!mailer.ready())throw new Problem("Dịch vụ gửi mã tạm thời chưa sẵn sàng. Vui lòng thử lại sau.");
        String email=CustomerAccountService.normalizeEmail(address);
        if(!limiter.allowReset(ip,hash(email)))
            throw new Problem("Vui lòng chờ 60 giây giữa hai lần gửi. Nếu đã đạt giới hạn, hãy thử lại sau 15 phút.");
        byte[] nonce=new byte[32];
        random.nextBytes(nonce);
        var ticket=new Ticket(email,HexFormat.of().formatHex(nonce),clock.millis());
        String pin=String.format(Locale.ROOT,"%06d",random.nextInt(1_000_000));
        String digest=hash(ticket.nonce+":"+pin);
        // Give every syntactically valid request the same verification screen.
        var account=accounts.findByEmail(email).filter(a->a.active() && !email.endsWith("@mensstore.local"));
        if(account.isEmpty())return ticket;
        boolean queued=Boolean.TRUE.equals(tx.execute(status->{
            var current=accounts.lockById(account.get().id()).filter(a->a.active()
                && email.equals(CustomerAccountService.normalizeEmail(a.email())));
            if(current.isEmpty())return false;
            var time=now();
            resets.prune(time.minusDays(2));
            resets.invalidateAll(current.get().id(),time);
            resets.insert(current.get().id(),digest,time.plusMinutes(MINUTES),time);
            return true;
        }));
        if(queued)mailer.send(email,pin,MINUTES,()->resets.deleteHash(digest));
        return ticket;
    }

    public void verify(Ticket ticket,String input){
        if(ticket==null)throw expired();
        synchronized(ticket){
            if(!live(ticket)||ticket.grant!=null)throw expired();
            String pin=input==null?"":input.strip();
            if(pin.matches("[0-9]{6}")){
                String digest=hash(ticket.nonce+":"+pin);
                if(resets.isUsable(digest,now())){
                    ticket.grant=digest;
                    return;
                }
            }
            if(--ticket.tries==0)throw new Problem("Bạn đã nhập sai 5 lần. Vui lòng yêu cầu mã mới.");
            throw new Problem("Mã không đúng hoặc đã hết hạn. Bạn còn "+ticket.tries+" lần thử.");
        }
    }

    public void reset(Ticket ticket, ResetPasswordForm form){
        if(ticket==null)throw expired();
        synchronized(ticket){
            if(!live(ticket)||ticket.grant==null)throw expired();
            if(!Objects.equals(form.getPassword(),form.getConfirmPassword()))
                throw new AccountValidationException("confirmPassword","Mật khẩu xác nhận không khớp.");
            if(!com.example.mens_store.model.StrongPasswordValidator.isStrong(form.getPassword()))
                throw new AccountValidationException("password","Mật khẩu chưa đủ mạnh.");
            String digest=ticket.grant;
            Long id=resets.accountId(digest).orElseThrow(PasswordResetService::expired);
            String encrypted=encoder.encode(form.getPassword());
            tx.executeWithoutResult(status->{
                var account=accounts.lockById(id).filter(a->a.active()
                    && ticket.email.equals(CustomerAccountService.normalizeEmail(a.email())))
                    .orElseThrow(PasswordResetService::expired);
                var time=now();
                if(!live(ticket)||resets.consume(digest,account.id(),time)!=1)throw expired();
                if(!accounts.updatePassword(id,encrypted))throw expired();
                resets.invalidateAll(id,time);
            });
            ticket.grant=null;
            ticket.tries=0;
        }
    }
}
