package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.email.v2.EmailContent;
import com.remosens.geospatials.email.v2.EmailService;
import com.remosens.geospatials.email.v2.VerificationEmailContentBuilder;
import com.remosens.geospatials.exception.v2.EmailDeliveryException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Safe SMTP delivery boundary used by the asynchronous outbox worker.
 * Provider and message-construction exceptions are never retained or exposed
 * because they can contain recipients, message bodies, or OTPs.
 */
@Service
@RequiredArgsConstructor
public class VerificationEmailDispatcher {

    private final EmailService emailService;
    private final VerificationEmailContentBuilder contentBuilder;

    public boolean isDeliveryDisabled() {
        return !emailService.isDeliveryEnabled();
    }

    public void deliverVerificationOtp(String recipientEmail, String otp) {
        try {
            EmailContent content = contentBuilder.buildVerificationEmail(otp);
            emailService.sendEmail(
                    recipientEmail,
                    content.subject(),
                    content.body()
            );
        } catch (RuntimeException exception) {
            throw new EmailDeliveryException();
        }
    }
}
