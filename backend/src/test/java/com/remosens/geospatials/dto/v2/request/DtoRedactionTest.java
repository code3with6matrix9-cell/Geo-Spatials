package com.remosens.geospatials.dto.v2.request;

import com.remosens.geospatials.enums.v2.AccountType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DtoRedactionTest {

    @Test
    void registrationRequestToStringRedactsPassword() {
        RegistrationRequest request = new RegistrationRequest(
                "Test Person",
                "person@example.com",
                "VerySecretPassword123!",
                "+919876543210",
                AccountType.LEARNER
        );

        String value = request.toString();

        assertTrue(value.contains("password=<redacted>"));
        assertFalse(value.contains("VerySecretPassword123!"));
    }

    @Test
    void emailVerificationRequestToStringRedactsOtp() {
        EmailVerificationRequest request = new EmailVerificationRequest(
                "person@example.com",
                "654321"
        );

        String value = request.toString();

        assertTrue(value.contains("otp=<redacted>"));
        assertFalse(value.contains("654321"));
    }
}
