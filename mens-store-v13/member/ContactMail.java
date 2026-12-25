package com.example.mens_store.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class ContactMail {
    private final ObjectProvider<JavaMailSender> sender;
    private final PasswordResetMailer settings;
    private final String from;

    public ContactMail(ObjectProvider<JavaMailSender> sender, PasswordResetMailer settings,
                       @Value("${shop.mail.from:}") String from) {
        this.sender=sender;
        this.settings=settings;
        this.from=from.trim();
    }
    public boolean ready() { return settings.isConfigured(); }
    private boolean deliver(String to, String subject, String body) {
        if (!ready()) return false;
        try {
            var message=new SimpleMailMessage();
            message.setTo(to);
            message.setFrom(from);
            message.setSubject("MENS STORE · "+subject);
            message.setText(body);
            sender.getObject().send(message);
            return true;
        } catch (org.springframework.mail.MailException | IllegalStateException e) {
            // Never log the message, recipient, credentials or verification code.
            return false;
        }
    }

    boolean code(String to,String pin) {
        return deliver(to,"Xác nhận email mới",
            "Mã xác nhận đổi email của bạn là "+pin+".\n\nMã có hiệu lực trong "+ContactCodes.MINUTES+
            " phút và chỉ dùng được một lần. Không chia sẻ mã này với bất kỳ ai.\n"+
            "Nếu bạn không yêu cầu đổi email, hãy bỏ qua thư này.\n\nMENS STORE");
    }

    boolean notifyPrevious(String to) {
        if (to==null || to.isBlank() || to.endsWith("@mensstore.local")) return false;
        return deliver(to,"Email đăng nhập đã thay đổi",
            "Email đăng nhập tài khoản MENS STORE của bạn vừa được thay đổi.\n"+
            "Nếu bạn không thực hiện thay đổi này, hãy liên hệ ngay với cửa hàng để được hỗ trợ.\n\nMENS STORE");
    }
}
