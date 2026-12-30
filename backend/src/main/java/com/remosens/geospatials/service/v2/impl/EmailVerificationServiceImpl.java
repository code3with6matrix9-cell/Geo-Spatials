package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.dto.v2.request.EmailVerificationRequest;
import com.remosens.geospatials.dto.v2.request.ResendVerificationRequest;
import com.remosens.geospatials.dto.v2.response.VerificationResponse;
import com.remosens.geospatials.exception.v2.EmailDeliveryException;
import com.remosens.geospatials.service.v2.EmailVerificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EmailVerificationServiceImpl implements EmailVerificationService {

    private final VerificationTransactionService transactionService;
    private final VerificationEmailDispatcher emailDispatcher;

    @Override
    public VerificationResponse verifyEmail(EmailVerificationRequest request) {
        String normalizedEmail = EmailNormalizer.normalize(request.email());
        String otp = request.otp() == null ? "" : request.otp().trim();

        if (!otp.matches("\\d{6}")) {
            throw new IllegalArgumentException(
                    "Invalid or expired verification code"
            );
        }

        VerificationTransactionService.VerificationOutcome outcome =
                transactionService.verifyEmail(normalizedEmail, otp);

        if (!outcome.verified()) {
            throw new IllegalArgumentException(
                    "Invalid or expired verification code"
            );
        }

        return new VerificationResponse(outcome.email(), true);
    }

    @Override
    public VerificationResponse resendVerification(
            ResendVerificationRequest request
    ) {
        String normalizedEmail = EmailNormalizer.normalize(request.email());

        // When delivery is disabled, return the same safe unavailable response
        // for every address without looking up whether an account exists.
        if (emailDispatcher.isDeliveryDisabled()) {
            throw new EmailDeliveryException();
        }

        // The outbox is populated transactionally only for eligible accounts;
        // the caller always receives the same generic accepted response, so
        // unknown, verified, throttled, and eligible addresses are
        // indistinguishable. Delivery is attempted asynchronously after
        // commit and failures are not exposed here.
        transactionService.prepareResend(normalizedEmail);

        return new VerificationResponse(normalizedEmail, false);
    }
}
