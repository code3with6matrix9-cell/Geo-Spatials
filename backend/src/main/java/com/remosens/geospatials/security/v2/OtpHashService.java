package com.remosens.geospatials.security.v2;

import com.remosens.geospatials.config.v2.EmailConfig;
import com.remosens.geospatials.config.v2.VerificationConfig;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Produces and verifies token-specific HMAC-SHA256 digests for email OTPs.
 *
 * <p>The configured HMAC secret must be standard Base64 (canonical padding,
 * no whitespace) that decodes to at least 32 cryptographically random bytes.
 * A suitable value can be generated without printing or reusing an existing
 * credential, for example with {@code openssl rand -base64 32}, and supplied
 * through {@code APP_VERIFICATION_OTP_HMAC_SECRET}. The decoded bytes are used
 * as the HMAC key. Malformed encodings, short values, obviously repetitive or
 * predictable values, placeholder values, and values reusing the SMTP password
 * (including case/whitespace variations) are rejected.</p>
 *
 * <p><strong>Key interpretation note:</strong> earlier versions used the raw
 * UTF-8 bytes of the configured text as the HMAC key. This strict format uses
 * the decoded Base64 bytes, so changing an existing deployment's key format
 * invalidates any outstanding verification tokens; see
 * {@code docs/CONFIGURATION.md}.</p>
 *
 * <p>When email delivery is disabled and no secret is configured, an ephemeral
 * process-local 32-byte key is generated instead so disabled startup remains
 * functional. The ephemeral key changes on restart and is never used when
 * email delivery is enabled.</p>
 */
@Service
public class OtpHashService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int EPHEMERAL_SECRET_BYTES = 32;
    private static final int MIN_SECRET_BYTES = 32;
    private static final int MIN_DISTINCT_DECODED_BYTES = 20;
    private static final int OTP_LENGTH = 6;
    private static final List<String> PLACEHOLDER_MARKERS = List.of(
            "change-me",
            "change_me",
            "changeme",
            "change-this",
            "change_this",
            "replace-me",
            "replace_me",
            "replaceme",
            "replace-with",
            "replace_with",
            "placeholder",
            "your-secret",
            "your_secret",
            "your-otp",
            "your_otp",
            "your-32",
            "your_32",
            "your-256",
            "your_256",
            "example-secret",
            "example_secret",
            "sample-secret",
            "sample_secret",
            "default-secret",
            "default_secret",
            "insecure",
            "do-not-use",
            "do_not_use",
            "not-a-secret",
            "not_a_secret",
            "test-only",
            "test_only"
    );

    private final byte[] secretKey;

    public OtpHashService(
            VerificationConfig verificationConfig,
            EmailConfig emailConfig
    ) {
        String configuredSecret = verificationConfig.getOtpHashSecret();

        if (emailConfig.isEnabled() || hasText(configuredSecret)) {
            this.secretKey = validateConfiguredSecret(
                    configuredSecret,
                    emailConfig.getPassword()
            );
        } else {
            // The feature is disabled and no secret is configured. Use an
            // ephemeral process-local key so disabled startup remains safe
            // without accepting a weak or shared secret.
            byte[] ephemeralSecret = new byte[EPHEMERAL_SECRET_BYTES];
            new SecureRandom().nextBytes(ephemeralSecret);
            this.secretKey = ephemeralSecret;
        }
    }

    /**
     * Hashes one OTP for a normalized email address and a specific token UUID.
     * The token UUID makes identical six-digit OTP values for later tokens
     * produce distinct hashes even when the same email and secret are used.
     */
    public String hash(String email, String otp, UUID tokenId) {
        String normalizedEmail = normalizeEmail(email);

        if (tokenId == null) {
            throw new IllegalArgumentException("Invalid verification token");
        }

        if (otp == null || !otp.matches("\\d{" + OTP_LENGTH + "}")) {
            throw new IllegalArgumentException("Invalid verification code");
        }

        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secretKey, HMAC_ALGORITHM));
            mac.update(normalizedEmail.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) 0);
            mac.update(tokenId.toString().getBytes(StandardCharsets.UTF_8));
            mac.update((byte) 0);
            byte[] digest = mac.doFinal(otp.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(
                    "Unable to process verification code"
            );
        }
    }

    public boolean matches(
            String email,
            String otp,
            UUID tokenId,
            String expectedHash
    ) {
        if (expectedHash == null
                || tokenId == null
                || otp == null
                || !otp.matches("\\d{" + OTP_LENGTH + "}")) {
            return false;
        }

        String candidateHash = hash(email, otp, tokenId);

        return MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.US_ASCII),
                expectedHash.getBytes(StandardCharsets.US_ASCII)
        );
    }

    private static byte[] validateConfiguredSecret(
            String secret,
            String smtpPassword
    ) {
        if (secret == null || secret.isEmpty()) {
            throw new IllegalStateException(
                    "OTP HMAC secret must be configured"
            );
        }
        if (!secret.equals(secret.trim()) || secret.chars().anyMatch(
                Character::isWhitespace
        )) {
            throw new IllegalStateException(
                    "OTP HMAC secret must be standard Base64 without whitespace"
            );
        }

        byte[] decodedSecret;
        try {
            decodedSecret = Base64.getDecoder().decode(secret);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "OTP HMAC secret must be valid standard Base64"
            );
        }
        String canonicalEncoding = Base64.getEncoder()
                .encodeToString(decodedSecret);
        if (!canonicalEncoding.equals(secret)) {
            throw new IllegalStateException(
                    "OTP HMAC secret must be canonical standard Base64"
            );
        }
        if (decodedSecret.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "OTP HMAC secret must decode to at least 32 random bytes"
            );
        }

        int distinctBytes = countDistinctBytes(decodedSecret);
        if (distinctBytes < MIN_DISTINCT_DECODED_BYTES) {
            throw new IllegalStateException(
                    "OTP HMAC secret must decode to at least 32 random bytes"
            );
        }

        String decodedText = new String(decodedSecret, StandardCharsets.ISO_8859_1);
        String normalizedRaw = secret.toLowerCase(Locale.ROOT);
        String normalizedDecoded = decodedText.toLowerCase(Locale.ROOT);
        if (PLACEHOLDER_MARKERS.stream().anyMatch(
                marker -> normalizedRaw.contains(marker)
                        || normalizedDecoded.contains(marker)
        )) {
            throw new IllegalStateException(
                    "OTP HMAC secret must not be a placeholder value"
            );
        }

        if (hasText(smtpPassword) && reusesSmtpPassword(
                secret,
                decodedText,
                smtpPassword
        )) {
            throw new IllegalStateException(
                    "OTP HMAC secret must not reuse the SMTP password"
            );
        }

        return decodedSecret;
    }

    private static boolean reusesSmtpPassword(
            String encodedSecret,
            String decodedSecretText,
            String smtpPassword
    ) {
        String normalizedSmtp = normalizeCredential(smtpPassword);
        if (normalizedSmtp.isEmpty()) {
            return false;
        }
        return sameCredential(encodedSecret, normalizedSmtp)
                || sameCredential(decodedSecretText, normalizedSmtp)
                || sameDecodedBytesAsSmtp(encodedSecret, smtpPassword);
    }

    private static boolean sameCredential(
            String candidate,
            String normalizedSmtp
    ) {
        String normalizedCandidate = normalizeCredential(candidate);
        return MessageDigest.isEqual(
                normalizedCandidate.getBytes(StandardCharsets.UTF_8),
                normalizedSmtp.getBytes(StandardCharsets.UTF_8)
        );
    }

    private static boolean sameDecodedBytesAsSmtp(
            String encodedSecret,
            String smtpPassword
    ) {
        byte[] decoded = Base64.getDecoder().decode(encodedSecret);
        String normalizedSmtp = normalizeCredential(smtpPassword);
        String normalizedDecoded = normalizeCredential(
                new String(decoded, StandardCharsets.UTF_8)
        );
        return MessageDigest.isEqual(
                normalizedDecoded.getBytes(StandardCharsets.UTF_8),
                normalizedSmtp.getBytes(StandardCharsets.UTF_8)
        );
    }

    private static String normalizeCredential(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder normalized = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (!Character.isWhitespace(character)) {
                normalized.append(Character.toLowerCase(character));
            }
        }
        return normalized.toString();
    }

    private static int countDistinctBytes(byte[] bytes) {
        boolean[] seen = new boolean[256];
        int distinct = 0;
        for (byte value : bytes) {
            int index = value & 0xFF;
            if (!seen[index]) {
                seen[index] = true;
                distinct++;
            }
        }
        return distinct;
    }

    private static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Invalid email address");
        }

        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
