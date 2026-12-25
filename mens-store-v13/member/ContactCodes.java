package com.example.mens_store.service;

import com.example.mens_store.config.CustomerPrincipal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** A single live challenge per customer on this store's single Spring Boot instance. */
@Component
public class ContactCodes {
    public static final int MINUTES = 10;
    private static final long LIFE = Duration.ofMinutes(MINUTES).toMillis();
    private static final long DELAY = Duration.ofSeconds(60).toMillis();
    private final Map<Long, Challenge> codes = new HashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final PasswordResetRateLimiter requests;
    private final Clock clock;
    private final PasswordEncoder encoder;

    static final class Challenge {
        final String session, target, hash;
        final int version;
        final long issued;
        int remaining = 5;
        Challenge(String session, String target, String hash, int version, long issued) {
            this.session=session;
            this.target=target;
            this.hash=hash;
            this.version=version;
            this.issued=issued;
        }
    }

    @org.springframework.beans.factory.annotation.Autowired
    public ContactCodes(PasswordEncoder encoder) { this(encoder, Clock.systemUTC()); }
    ContactCodes(PasswordEncoder encoder, Clock clock) {
        this.encoder=encoder;
        this.clock=clock;
        this.requests=new PasswordResetRateLimiter(clock);
    }

    public static final class Invalid extends IllegalArgumentException {
        Invalid(String message) { super(message); }
    }
    private static Invalid expired() {
        return new Invalid("Mã đã hết hạn hoặc không còn hiệu lực. Vui lòng yêu cầu mã mới.");
    }
    private synchronized Challenge lookup(CustomerPrincipal actor, String session) {
        var item=codes.get(actor.accountId());
        if (item==null || !item.session.equals(session) || item.version!=actor.passwordVersion()) return null;
        if (clock.millis()-item.issued>=LIFE) {
            codes.remove(actor.accountId());
            return null;
        }
        return item;
    }

    String target(CustomerPrincipal actor, String session) {
        var item=lookup(actor,session);
        return item==null ? null : item.target;
    }
    int waitSeconds(CustomerPrincipal actor, String session) {
        var item=lookup(actor,session);
        return item==null ? 0 : (int)Math.max(0,(item.issued+DELAY-clock.millis()+999)/1000);
    }
    private static String addressKey(String target) {
        try {
            return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(target.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    private synchronized void put(long id, Challenge item, Challenge required) {
        long now=clock.millis();
        codes.values().removeIf(c -> now-c.issued>=LIFE);
        var old=codes.get(id);
        if (required!=null && required!=old) throw expired();
        if (old!=null && now-old.issued<DELAY)
            throw new Invalid("Vui lòng chờ đủ 60 giây trước khi yêu cầu mã mới.");
        if ((old==null && codes.size()>=5000) || !requests.allow("member-"+id, addressKey(item.target)))
            throw new Invalid("Đã đạt giới hạn gửi mã. Vui lòng thử lại sau 15 phút.");
        codes.put(id,item);
    }

    void send(CustomerPrincipal actor, String session, String target, boolean resend, ContactMail mail) {
        var previous=lookup(actor,session);
        if (resend && (previous==null || !previous.target.equals(target))) throw expired();
        String pin=String.format(Locale.ROOT,"%06d",random.nextInt(1_000_000));
        var challenge=new Challenge(session,target,encoder.encode(pin),actor.passwordVersion(),clock.millis());
        put(actor.accountId(),challenge,resend?previous:null);
        if (!mail.code(target,pin)) {
            synchronized(this) { codes.remove(actor.accountId(),challenge); }
            throw new Invalid("Chưa gửi được mã xác nhận. Email hiện tại vẫn được giữ nguyên. Vui lòng thử lại sau.");
        }
    }

    String consume(CustomerPrincipal actor, String session, String pin) {
        var item=lookup(actor,session);
        if (item==null) throw expired();
        // Do not hold the shared map lock during password hashing.
        boolean valid=pin!=null && pin.matches("[0-9]{6}") && encoder.matches(pin,item.hash);
        synchronized(this) {
            if (lookup(actor,session)!=item) throw expired();
            if (valid) {
                codes.remove(actor.accountId());
                return item.target;
            }
            if (--item.remaining==0) {
                codes.remove(actor.accountId());
                throw new Invalid("Đã nhập sai 5 lần. Vui lòng yêu cầu mã mới.");
            }
            throw new Invalid("Mã xác nhận chưa đúng. Bạn còn "+item.remaining+" lần thử.");
        }
    }
}
