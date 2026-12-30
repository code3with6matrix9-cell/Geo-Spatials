package com.remosens.geospatials.email.v2;

import com.remosens.geospatials.config.v2.EmailConfig;
import com.remosens.geospatials.exception.v2.EmailDeliveryException;
import jakarta.annotation.PostConstruct;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.util.Properties;

@Service
@RequiredArgsConstructor
public class SmtpEmailService implements EmailService {

    private final EmailConfig emailConfig;

    private JavaMailSenderImpl mailSender;

    @PostConstruct
    private void initialize() {

        if (!emailConfig.isEnabled()) {
            return;
        }

        JavaMailSenderImpl sender = new JavaMailSenderImpl();

        sender.setHost(emailConfig.getHost().trim());
        sender.setPort(emailConfig.getPort());
        sender.setUsername(emailConfig.getUsername().trim());
        sender.setPassword(emailConfig.getPassword());
        sender.setDefaultEncoding("UTF-8");

        Properties properties = sender.getJavaMailProperties();

        properties.setProperty("mail.smtp.auth", "true");

        // STARTTLS is mandatory. Never fall back to plaintext SMTP.
        properties.setProperty("mail.smtp.starttls.enable", "true");
        properties.setProperty("mail.smtp.starttls.required", "true");
        // Verify the SMTP server certificate matches the configured host.
        properties.setProperty("mail.smtp.ssl.checkserveridentity", "true");

        properties.setProperty(
                "mail.smtp.connectiontimeout",
                String.valueOf(emailConfig.getConnectionTimeout())
        );

        properties.setProperty(
                "mail.smtp.timeout",
                String.valueOf(emailConfig.getReadTimeout())
        );

        properties.setProperty(
                "mail.smtp.writetimeout",
                String.valueOf(emailConfig.getWriteTimeout())
        );

        this.mailSender = sender;
    }

    @Override
    public boolean isDeliveryEnabled() {
        return emailConfig.isEnabled();
    }

    @Override
    public void sendEmail(String recipient, String subject, String body) {

        if (!emailConfig.isEnabled() || mailSender == null) {
            throw new EmailDeliveryException();
        }

        validateEmailInput(recipient, subject, body);

        try {
            MimeMessage message = mailSender.createMimeMessage();

            MimeMessageHelper helper = new MimeMessageHelper(
                    message,
                    false,
                    "UTF-8"
            );

            InternetAddress senderAddress = new InternetAddress(
                    emailConfig.getFromAddress().trim(),
                    emailConfig.getFromName().trim(),
                    "UTF-8"
            );

            senderAddress.validate();

            helper.setFrom(senderAddress);
            helper.setTo(recipient.trim());
            helper.setSubject(subject);
            helper.setText(body, false);

            mailSender.send(message);

        } catch (MailException exception) {

            // Do not log or retain the original exception.
            // SMTP exceptions can contain the failed message and OTP.
            throw new EmailDeliveryException();

        } catch (Exception exception) {

            // Keep internal message construction details out of API errors.
            throw new EmailDeliveryException();
        }
    }

    private void validateEmailInput(
            String recipient,
            String subject,
            String body
    ) {

        if (recipient == null || recipient.isBlank()) {
            throw new IllegalArgumentException(
                    "Recipient email cannot be empty"
            );
        }

        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException(
                    "Email subject cannot be empty"
            );
        }

        if (body == null || body.isBlank()) {
            throw new IllegalArgumentException(
                    "Email body cannot be empty"
            );
        }

        if (containsHeaderInjection(recipient)
                || containsHeaderInjection(subject)) {
            throw new IllegalArgumentException(
                    "Invalid email header input"
            );
        }

        try {
            InternetAddress address = new InternetAddress(
                    recipient.trim(),
                    true
            );

            address.validate();

        } catch (Exception exception) {
            throw new IllegalArgumentException(
                    "Invalid recipient email address"
            );
        }
    }

    private boolean containsHeaderInjection(String value) {
        return value.contains("\r") || value.contains("\n");
    }
}
