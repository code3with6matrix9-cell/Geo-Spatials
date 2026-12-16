package com.remosens.geospatials.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * SMTP implementation of the provider-neutral email boundary.
 *
 * <p>It is only configured when both {@code spring.mail.host} (which creates a
 * {@link JavaMailSender}) and {@code app.map.consent-links.from-address} are present.
 * The application never invents credentials or silently falls back to sending.</p>
 */
@Component
@RequiredArgsConstructor
public class SmtpEmailSender implements EmailSender {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${app.map.consent-links.from-address:}")
    private String fromAddress;

    @Override
    public boolean isConfigured() {
        return fromAddress != null
                && !fromAddress.isBlank()
                && mailSenderProvider.getIfAvailable() != null;
    }

    @Override
    public void send(EmailMessage message) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || fromAddress == null || fromAddress.isBlank()) {
            throw new IllegalStateException("SMTP email delivery is not configured");
        }
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(fromAddress.trim());
        mail.setTo(message.to());
        mail.setSubject(message.subject());
        mail.setText(message.body());
        mailSender.send(mail);
    }
}
