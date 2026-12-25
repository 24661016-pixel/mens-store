package com.example.mens_store.service;

import com.example.mens_store.config.CustomerPrincipal;
import com.example.mens_store.model.CustomerAccount;
import com.example.mens_store.repository.CustomerAccountRepository;
import com.example.mens_store.repository.PasswordResetRepository;
import com.example.mens_store.service.ContactCodes.Invalid;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ContactChangeService {
    private static final String EMAIL_USED="Email này đã được sử dụng. Vui lòng chọn email khác.";
    private static final String PHONE_USED="Số điện thoại này đã được sử dụng. Vui lòng chọn số khác.";
    private final CustomerAccountRepository accounts;
    private final PasswordResetRepository resets;
    private final PasswordEncoder passwords;
    private final ContactCodes codes;
    private final ContactMail mail;
    private final JdbcTemplate db;
    private final Validator validator;
    private final TransactionTemplate tx;
    private final String admin;
    private final Map<Long,Failures> failed = new HashMap<>();
    private record Failures(long until,int count) {}
    private record Address(@Email String email) {}

    public ContactChangeService(CustomerAccountRepository accounts, PasswordResetRepository resets,
            PasswordEncoder passwords, ContactCodes codes, ContactMail mail, JdbcTemplate db,
            Validator validator, PlatformTransactionManager transactions,
            @Value("${shop.admin.username}") String admin) {
        this.accounts=accounts;
        this.resets=resets;
        this.passwords=passwords;
        this.codes=codes;
        this.mail=mail;
        this.db=db;
        this.validator=validator;
        this.tx=new TransactionTemplate(transactions);
        this.admin=admin.trim();
    }

    private CustomerAccount current(CustomerPrincipal actor, boolean lock) {
        if (actor==null) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var row=lock?accounts.lockById(actor.accountId()):accounts.findById(actor.accountId());
        return row.filter(a -> a.active() && a.passwordVersion()==actor.passwordVersion()
                && (actor.getUsername().equals(a.phone()) || actor.getUsername().equalsIgnoreCase(a.email())))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
    public String value(CustomerPrincipal actor,boolean email) {
        var a=current(actor,false);
        return email?a.email():a.phone();
    }
    private void verify(CustomerAccount account,String password) {
        long now=System.currentTimeMillis();
        synchronized(failed) {
            failed.values().removeIf(v -> v.until()<=now);
            var existing=failed.get(account.id());
            if (existing!=null && existing.count()>=5)
                throw new Invalid("Bạn đã nhập sai mật khẩu nhiều lần. Vui lòng thử lại sau 15 phút.");
        }
        boolean valid=password!=null && !password.isBlank() && password.length()<=72 &&
                password.getBytes(StandardCharsets.UTF_8).length<=72 && passwords.matches(password,account.passwordHash());
        synchronized(failed) {
            if (valid) {failed.remove(account.id()); return;}
            failed.compute(account.id(), (id,old) -> old==null ? new Failures(now+900000,1) :
                    new Failures(old.until(),old.count()+1));
        }
        throw new Invalid("Mật khẩu hiện tại chưa đúng.");
    }
    static String phone(String raw) {
        String number=Objects.toString(raw,"").strip().replaceAll("[ .-]","");
        if (number.startsWith("+84")) number="0"+number.substring(3);
        if (!number.matches("0[0-9]{9}"))
            throw new Invalid("Số điện thoại cần có 10 chữ số, bắt đầu bằng 0.");
        return number;
    }
    public boolean changePhone(CustomerPrincipal actor, String raw, String password) {
        String candidate=phone(raw);
        var before=current(actor,false);
        verify(before,password);
        boolean loginByPhone=actor.getUsername().equals(before.phone());
        try {
            tx.executeWithoutResult(status -> {
                var a=current(actor,true);
                if (candidate.equals(a.phone())) throw new Invalid("Vui lòng nhập số khác số đang dùng.");
                if (candidate.equals(admin) || accounts.findByPhone(candidate).isPresent()) throw new Invalid(PHONE_USED);
                int changed=db.update("UPDATE tai_khoan SET so_dien_thoai=?,mat_khau_version=mat_khau_version+? WHERE tai_khoan_id=?",
                        candidate,loginByPhone?1:0,a.id());
                if (changed!=1) throw new Invalid("Chưa lưu được số điện thoại. Vui lòng thử lại.");
                if (loginByPhone) resets.invalidateAll(a.id(),LocalDateTime.now(ZoneOffset.UTC));
            });
        } catch (DuplicateKeyException ex) { throw new Invalid(PHONE_USED); }
        return loginByPhone;
    }
    public boolean canSend() { return mail.ready(); }
    public String pending(CustomerPrincipal actor, String session) { return codes.target(actor,session); }
    public int waitSeconds(CustomerPrincipal actor, String session) { return codes.waitSeconds(actor,session); }
    private void available(CustomerAccount account,String next) {
        if (next.equalsIgnoreCase(account.email())) throw new Invalid("Vui lòng nhập email khác email đang dùng.");
        if (next.equalsIgnoreCase(admin) || accounts.findByEmail(next).isPresent()) throw new Invalid(EMAIL_USED);
    }
    public void requestEmail(CustomerPrincipal actor,String session,String raw,String password) {
        String next=CustomerAccountService.normalizeEmail(raw);
        if (next.length()>150 || !next.matches("[^\\s@\\p{Cntrl}]+@[^\\s@\\p{Cntrl}]+\\.[^\\s@\\p{Cntrl}]+")
                || next.endsWith("@mensstore.local") || !validator.validate(new Address(next)).isEmpty())
            throw new Invalid("Vui lòng nhập địa chỉ email hợp lệ.");
        var a=current(actor,false);
        verify(a,password);
        available(a,next);
        codes.send(actor,session,next,false,mail);
    }

    public void resend(CustomerPrincipal actor,String session) {
        var a=current(actor,false);
        var next=codes.target(actor,session);
        if (next==null) throw new Invalid("Mã đã hết hạn. Vui lòng nhập lại email và mật khẩu.");
        available(a,next);
        codes.send(actor,session,next,true,mail);
    }

    /** Recheck ownership and uniqueness inside the write transaction. Send the notice only after commit. */
    public boolean confirmEmail(CustomerPrincipal actor, String session, String code) {
        String next=codes.consume(actor,session,code);
        String previous;
        try {
            previous=tx.execute(status -> {
                var a=current(actor,true);
                available(a,next);
                if (db.update("UPDATE tai_khoan SET email=?,mat_khau_version=mat_khau_version+1 WHERE tai_khoan_id=?",
                        next,a.id())!=1)
                    throw new Invalid("Chưa lưu được email. Vui lòng yêu cầu mã mới.");
                resets.invalidateAll(a.id(),LocalDateTime.now(ZoneOffset.UTC));
                return a.email();
            });
        } catch (DuplicateKeyException ex) { throw new Invalid(EMAIL_USED); }
        return mail.notifyPrevious(previous);
    }
}
