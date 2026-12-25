package com.example.mens_store.service;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class PasswordResetMailer {
    private static final Logger LOG=LoggerFactory.getLogger(PasswordResetMailer.class);
    private final ObjectProvider<JavaMailSender> sender;
    private final String host, from;
    private final boolean credentialsReady;
    private volatile long retryAfter;
    private final ThreadPoolExecutor outbox=new ThreadPoolExecutor(2,2,30,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(32),Thread.ofPlatform().daemon(true).name("recovery-mail-",1).factory());

    public PasswordResetMailer(ObjectProvider<JavaMailSender> sender,
            @Value("${spring.mail.host:}") String host, @Value("${shop.mail.from:}") String from,
            @Value("${spring.mail.username:}") String username, @Value("${spring.mail.password:}") String secret,
            @Value("${spring.mail.properties.mail.smtp.auth:true}") boolean auth) {
        this.sender=sender;
        this.host=host.strip();
        this.from=from.strip();
        this.credentialsReady=!auth || (!username.isBlank() && !secret.isBlank());
        outbox.allowCoreThreadTimeOut(true);
    }

    public boolean isConfigured() {
        return credentialsReady && !host.isBlank() && from.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
            && sender.getIfAvailable()!=null;
    }
    public boolean ready() {
        return isConfigured() && retryAfter<=System.currentTimeMillis() && outbox.getQueue().remainingCapacity()>0;
    }
    @PreDestroy public void stop(){outbox.shutdownNow();}

    // Never wait on SMTP in the account lookup response. Do not log the email, OTP or SMTP exception.
    void send(String email,String code,int minutes,Runnable revoke){
        var message=new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("MENS STORE · Mã xác nhận đặt lại mật khẩu");
        message.setText("Xin chào,\n\nMã đặt lại mật khẩu MENS STORE của bạn là\n\n"+code+
            "\n\nNhập mã này tại trang bạn vừa yêu cầu khôi phục. Mã chỉ dùng một lần trong "+minutes+" phút."+
            "\nChỉ sử dụng mã mới nhất. Đừng chia sẻ mã với bất kỳ ai, kể cả nhân viên cửa hàng."+
            "\n\nNếu bạn không yêu cầu, hãy bỏ qua email này. Mật khẩu chưa thay đổi.\n\nMENS STORE");
        try {
            outbox.execute(()->{
                try { sender.getObject().send(message); }
                catch(RuntimeException ex){
                    if(ex instanceof MailAuthenticationException || ex.getCause() instanceof jakarta.mail.MessagingException)
                        retryAfter=System.currentTimeMillis()+30000;
                    LOG.warn("Gửi thư khôi phục thất bại. Kiểm tra kết nối và cấu hình SMTP của cửa hàng.");
                    revoke.run();
                }
            });
        } catch(RejectedExecutionException ex) {
            revoke.run();
            retryAfter=System.currentTimeMillis()+30000;
        }
    }
}
