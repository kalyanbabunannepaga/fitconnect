package com.fitconnect.profile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Sends real email over SMTP (Gmail by default). */
@Component
public class EmailSender implements MessageSender {

    private static final Logger log = LoggerFactory.getLogger(EmailSender.class);

    private final JavaMailSender mail;
    private final String from;
    private final boolean configured;

    public EmailSender(JavaMailSender mail,
                       @Value("${spring.mail.username}") String username,
                       @Value("${spring.mail.password}") String password) {
        this.mail = mail;
        this.from = username;
        this.configured = !username.isBlank() && !password.isBlank();
    }

    @Override
    public boolean ready() {
        return configured;
    }

    @Override
    public void send(String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        try {
            mail.send(message);
        } catch (MailException e) {
            // The text holds a login code and the address is personal, so log neither.
            log.warn("Could not send email: {}", e.getClass().getSimpleName());
        }
    }
}
