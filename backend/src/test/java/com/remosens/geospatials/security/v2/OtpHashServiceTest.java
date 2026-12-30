package com.remosens.geospatials.security.v2;

import com.remosens.geospatials.config.v2.EmailConfig;
import com.remosens.geospatials.config.v2.VerificationConfig;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OtpHashServiceTest {

    // Base64 of deterministic test bytes 00..1f (32 distinct decoded bytes).
    private static final String TEST_SECRET =
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=";
    // Base64 of deterministic test bytes 20..3f.
    private static final String OTHER_SECRET =
            "ICEiIyQlJicoKSorLC0uLzAxMjM0NTY3ODk6Ozw9Pj8=";
    private static final UUID TOKEN_ID =
            UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID OTHER_TOKEN_ID =
            UUID.fromString("00000000-0000-4000-8000-000000000002");

    @Test
    void hashIsDeterministicHexHmacAndNotPlainOtp() {
        OtpHashService service = service(TEST_SECRET, new EmailConfig());
        String first = service.hash("person@example.com", "123456", TOKEN_ID);
        String second = service.hash(
                " PERSON@Example.COM ",
                "123456",
                TOKEN_ID
        );

        assertEquals(first, second);
        assertEquals(64, first.length());
        assertTrue(first.matches("[0-9a-f]{64}"));
        assertNotEquals("123456", first);
        assertFalse(first.contains("123456"));
    }

    @Test
    void hashUsesDecodedBase64BytesAndIsBoundToEmailSecretAndTokenIdentity() {
        OtpHashService first = service(TEST_SECRET, new EmailConfig());
        OtpHashService differentSecret = service(OTHER_SECRET, new EmailConfig());

        String base = first.hash("person@example.com", "123456", TOKEN_ID);
        String otherEmail = first.hash(
                "other@example.com",
                "123456",
                TOKEN_ID
        );
        String otherSecret = differentSecret.hash(
                "person@example.com",
                "123456",
                TOKEN_ID
        );
        String identicalOtpOtherToken = first.hash(
                "person@example.com",
                "123456",
                OTHER_TOKEN_ID
        );

        assertNotEquals(base, otherEmail);
        assertNotEquals(base, otherSecret);
        assertNotEquals(base, identicalOtpOtherToken);
    }

    @Test
    void matchesUsesSafeComparisonAndRejectsWrongInputs() {
        OtpHashService service = service(TEST_SECRET, new EmailConfig());
        String hash = service.hash("person@example.com", "123456", TOKEN_ID);

        assertTrue(service.matches(
                " PERSON@example.com ",
                "123456",
                TOKEN_ID,
                hash
        ));
        assertFalse(service.matches(
                "person@example.com",
                "123457",
                TOKEN_ID,
                hash
        ));
        assertFalse(service.matches(
                "other@example.com",
                "123456",
                TOKEN_ID,
                hash
        ));
        assertFalse(service.matches(
                "person@example.com",
                "123456",
                OTHER_TOKEN_ID,
                hash
        ));
        assertFalse(service.matches(
                "person@example.com",
                "12345",
                TOKEN_ID,
                hash
        ));
        assertFalse(service.matches(
                "person@example.com",
                "123456",
                TOKEN_ID,
                null
        ));
        assertFalse(service.matches(
                "person@example.com",
                "123456",
                null,
                hash
        ));
    }

    @Test
    void invalidOtpAndMissingTokenIdAreRejected() {
        OtpHashService service = service(TEST_SECRET, new EmailConfig());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.hash("person@example.com", "12345", TOKEN_ID)
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> service.hash(" ", "123456", TOKEN_ID)
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> service.hash("person@example.com", "123456", null)
        );
    }

    @Test
    void enabledConfigurationRejectsMissingMalformedShortAndNonCanonicalSecrets() {
        EmailConfig enabledEmail = enabledEmailConfig();

        assertRejectsWithoutLeakingSecret(null, enabledEmail);
        assertRejectsWithoutLeakingSecret("", enabledEmail);
        assertRejectsWithoutLeakingSecret("   ", enabledEmail);
        assertRejectsWithoutLeakingSecret(
                "test-only-otp-hmac-secret-0123456789abcdef",
                enabledEmail
        );
        assertRejectsWithoutLeakingSecret(
                " " + TEST_SECRET,
                enabledEmail
        );
        assertRejectsWithoutLeakingSecret(
                TEST_SECRET.replace("=", ""),
                enabledEmail
        );
        byte[] binary = new byte[32];
        for (int index = 0; index < binary.length; index++) {
            binary[index] = (byte) 0xFB;
        }
        String urlSafeEncoding = Base64.getUrlEncoder()
                .encodeToString(binary);
        assertTrue(urlSafeEncoding.contains("-") || urlSafeEncoding.contains("_"));
        assertRejectsWithoutLeakingSecret(urlSafeEncoding, enabledEmail);
        assertRejectsWithoutLeakingSecret(
                Base64.getEncoder().encodeToString(new byte[31]),
                enabledEmail
        );
        assertRejectsWithoutLeakingSecret(
                Base64.getEncoder().encodeToString(
                        "short-secret-value".getBytes(StandardCharsets.UTF_8)
                ),
                enabledEmail
        );
    }

    @Test
    void predictableLongSecretsAndPlaceholdersAreRejected() {
        EmailConfig enabledEmail = enabledEmailConfig();

        // "a".repeat(64) is syntactically standard Base64 for 48 low-diversity bytes.
        assertRejectsWithoutLeakingSecret("a".repeat(64), enabledEmail);
        assertRejectsWithoutLeakingSecret(
                "0123456789abcdef".repeat(4),
                enabledEmail
        );
        assertRejectsWithoutLeakingSecret(
                Base64.getEncoder().encodeToString(
                        "password".repeat(8).getBytes(StandardCharsets.UTF_8)
                ),
                enabledEmail
        );
        assertRejectsWithoutLeakingSecret(
                Base64.getEncoder().encodeToString(
                        "0123456789abcdef0123456789abcdef"
                                .getBytes(StandardCharsets.UTF_8)
                ),
                enabledEmail
        );
        assertRejectsWithoutLeakingSecret(
                Base64.getEncoder().encodeToString(
                        "change-me-change-me-change-me-change-me"
                                .getBytes(StandardCharsets.UTF_8)
                ),
                enabledEmail
        );
        assertRejectsWithoutLeakingSecret(
                Base64.getEncoder().encodeToString(
                        "replace-with-a-real-random-secret-value"
                                .getBytes(StandardCharsets.UTF_8)
                ),
                enabledEmail
        );
    }

    @Test
    void smtpPasswordReuseIsRejectedIncludingWhitespaceAndCaseVariations() {
        EmailConfig exactReuse = enabledEmailConfig();
        exactReuse.setPassword(TEST_SECRET);
        assertRejectsWithoutLeakingSecret(TEST_SECRET, exactReuse);

        EmailConfig normalizedReuse = enabledEmailConfig();
        normalizedReuse.setPassword(
                "  " + TEST_SECRET.toLowerCase() + "  "
        );
        assertRejectsWithoutLeakingSecret(TEST_SECRET, normalizedReuse);

        String smtpLikeValue =
                "SeparateSmtpPassword-0123456789!@#$%^&*()";
        String encoded = Base64.getEncoder().encodeToString(
                smtpLikeValue.getBytes(StandardCharsets.UTF_8)
        );
        EmailConfig decodedReuse = enabledEmailConfig();
        decodedReuse.setPassword(
                "  separate smtp   password-0123456789!@#$%^&*()  "
        );
        assertRejectsWithoutLeakingSecret(encoded, decodedReuse);
    }

    @Test
    void configuredWeakSecretIsRejectedEvenWhenEmailDeliveryIsDisabled() {
        EmailConfig disabledEmail = new EmailConfig();

        assertThrows(
                IllegalStateException.class,
                () -> service("too-short", disabledEmail)
        );
        assertThrows(
                IllegalStateException.class,
                () -> service(
                        "placeholder-value-placeholder-value",
                        disabledEmail
                )
        );
        assertThrows(
                IllegalStateException.class,
                () -> service("a".repeat(64), disabledEmail)
        );
    }

    @Test
    void enabledConfigurationAcceptsSeparateStrongSecret() {
        OtpHashService service = assertDoesNotThrow(
                () -> service(TEST_SECRET, enabledEmailConfig())
        );

        assertTrue(service.matches(
                "person@example.com",
                "123456",
                TOKEN_ID,
                service.hash("person@example.com", "123456", TOKEN_ID)
        ));
    }

    @Test
    void disabledConfigurationCanStartAndHashWithoutConfiguredSecret() {
        OtpHashService service = new OtpHashService(
                new VerificationConfig(),
                new EmailConfig()
        );

        String hash = service.hash("person@example.com", "123456", TOKEN_ID);
        assertEquals(64, hash.length());
    }

    private static void assertRejectsWithoutLeakingSecret(
            String secret,
            EmailConfig emailConfig
    ) {
        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> service(secret, emailConfig)
        );
        assertFalse(exception.getMessage() == null
                || exception.getMessage().isBlank());
        if (secret != null && !secret.isBlank()) {
            assertFalse(exception.getMessage().contains(secret));
        }
        String smtpPassword = emailConfig.getPassword();
        if (smtpPassword != null && !smtpPassword.isBlank()) {
            assertFalse(exception.getMessage().contains(smtpPassword));
        }
    }

    private static OtpHashService service(
            String secret,
            EmailConfig emailConfig
    ) {
        VerificationConfig verificationConfig = new VerificationConfig();
        verificationConfig.setOtpHashSecret(secret);
        return new OtpHashService(verificationConfig, emailConfig);
    }

    private static EmailConfig enabledEmailConfig() {
        EmailConfig emailConfig = new EmailConfig();
        emailConfig.setEnabled(true);
        emailConfig.setUsername("sender@example.com");
        emailConfig.setPassword("test-only-app-password");
        emailConfig.setFromAddress("sender@example.com");
        return emailConfig;
    }
}
