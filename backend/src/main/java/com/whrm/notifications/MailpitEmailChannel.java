package com.whrm.notifications;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** SMTP email channel backed by Spring Mail (Mailpit in development). */
@Component
public class MailpitEmailChannel implements NotificationChannel {

    private final JavaMailSender mailSender;
    private final String fromAddress;

    /** Constructor injection. */
    public MailpitEmailChannel(
            JavaMailSender mailSender,
            @Value("${whrm.mail-from:noreply@whrm.local}") String fromAddress) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
    }

    @Override
    public String getChannelType() {
        return "EMAIL";
    }

    @Override
    public void send(OutboxNotification notification) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(notification.getRecipient());
            message.setSubject(notification.getSubject());
            message.setText(notification.getBody());
            mailSender.send(message);
        } catch (MailException ex) {
            throw new NotificationException("SMTP send failed: " + ex.getMessage(), ex);
        }
    }
}
