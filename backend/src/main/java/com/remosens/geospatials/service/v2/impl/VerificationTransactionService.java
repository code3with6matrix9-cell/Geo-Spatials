package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.dto.v2.request.RegistrationRequest;
import com.remosens.geospatials.entity.v2.EmailDeliveryOutbox;
import com.remosens.geospatials.entity.v2.EmailVerificationToken;
import com.remosens.geospatials.entity.v2.User;
import com.remosens.geospatials.enums.v2.EmailDeliveryStatus;
import com.remosens.geospatials.exception.v2.DuplicateResourceException;
import com.remosens.geospatials.repository.v2.EmailDeliveryOutboxRepository;
import com.remosens.geospatials.repository.v2.EmailVerificationTokenRepository;
import com.remosens.geospatials.repository.v2.UserRepository;
import com.remosens.geospatials.security.v2.OtpHashService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class VerificationTransactionService {

    static final Duration OTP_VALIDITY = Duration.ofMinutes(10);
    static final int MAX_FAILED_ATTEMPTS = 5;
    static final Duration RESEND_WINDOW = Duration.ofHours(1);
    static final int MAX_TOKEN_REQUESTS_PER_WINDOW = 5;
    private static final String PENDING_TOKEN_HASH_PREFIX = "pending:";
    private static final List<EmailDeliveryStatus> UNFINISHED_OUTBOX_STATUSES =
            List.of(
                    EmailDeliveryStatus.PENDING,
                    EmailDeliveryStatus.PROCESSING
            );

    private final UserRepository userRepository;
    private final EmailVerificationTokenRepository tokenRepository;
    private final EmailDeliveryOutboxRepository outboxRepository;
    private final PasswordEncoder passwordEncoder;
    private final OtpHashService otpHashService;
    private final Clock clock;

    public VerificationTransactionService(
            UserRepository userRepository,
            EmailVerificationTokenRepository tokenRepository,
            EmailDeliveryOutboxRepository outboxRepository,
            PasswordEncoder passwordEncoder,
            OtpHashService otpHashService,
            @Qualifier("verificationClock") Clock clock
    ) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.outboxRepository = outboxRepository;
        this.passwordEncoder = passwordEncoder;
        this.otpHashService = otpHashService;
        this.clock = clock;
    }

    /**
     * Persists a new account, a placeholder-hash verification token, and a
     * durable outbox row in one transaction. Passwords are always encoded
     * before the duplicate lookup so existing and new registrations share the
     * dominant timing cost and duplicate checks cannot be used for timing
     * enumeration. Returns {@code false} for an already registered normalized
     * email without creating a token or outbox row.
     */
    @Transactional
    public boolean registerUser(RegistrationRequest request) {
        String normalizedEmail = EmailNormalizer.normalize(request.email());
        String passwordHash = passwordEncoder.encode(request.password());

        if (userRepository.existsByEmail(normalizedEmail)) {
            return false;
        }

        User user = User.builder()
                .fullName(request.fullName().trim())
                .email(normalizedEmail)
                .passwordHash(passwordHash)
                .mobileNumber(request.mobileNumber().trim())
                .accountType(request.accountType())
                .emailVerified(false)
                .build();

        try {
            User savedUser = userRepository.saveAndFlush(user);
            Instant now = clock.instant();

            EmailVerificationToken savedToken = createPendingToken(
                    savedUser,
                    now
            );
            enqueueOutbox(savedToken, normalizedEmail, now);
            return true;
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateResourceException(
                    "Registration conflicts with an existing account"
            );
        }
    }

    @Transactional
    public VerificationOutcome verifyEmail(
            String email,
            String otp
    ) {
        String normalizedEmail = EmailNormalizer.normalize(email);

        Optional<User> userResult =
                userRepository.findByEmailForUpdate(normalizedEmail);

        if (userResult.isEmpty() || userResult.get().isEmailVerified()) {
            return VerificationOutcome.invalid();
        }

        User user = userResult.get();

        Optional<EmailVerificationToken> tokenResult =
                tokenRepository.findActiveByUserIdForUpdate(user.getId());

        if (tokenResult.isEmpty()) {
            return VerificationOutcome.invalid();
        }

        EmailVerificationToken token = tokenResult.get();

        // Sample one transaction instant only after both pessimistic locks are
        // held, and reuse it for every expiry/attempt/use timestamp.
        Instant now = clock.instant();

        if (token.getUsedAt() != null || token.getRevokedAt() != null) {
            return VerificationOutcome.invalid();
        }

        if (!token.getExpiresAt().isAfter(now)) {
            token.setRevokedAt(now);
            tokenRepository.save(token);
            cancelUnfinishedOutbox(token.getId());
            return VerificationOutcome.invalid();
        }

        if (token.getAttemptCount() >= MAX_FAILED_ATTEMPTS) {
            token.setRevokedAt(now);
            tokenRepository.save(token);
            cancelUnfinishedOutbox(token.getId());
            return VerificationOutcome.invalid();
        }

        if (!otpHashService.matches(
                normalizedEmail,
                otp,
                token.getId(),
                token.getTokenHash()
        )) {
            token.setAttemptCount(token.getAttemptCount() + 1);

            if (token.getAttemptCount() >= MAX_FAILED_ATTEMPTS) {
                token.setRevokedAt(now);
                cancelUnfinishedOutbox(token.getId());
            }

            tokenRepository.save(token);
            return VerificationOutcome.invalid();
        }

        token.setUsedAt(now);
        tokenRepository.save(token);
        cancelUnfinishedOutbox(token.getId());

        user.setEmailVerified(true);
        userRepository.save(user);

        return VerificationOutcome.success(user.getEmail());
    }

    /**
     * Rotates the active token and enqueues one durable outbox row in the same
     * transaction when the account exists, is unverified, and is within the
     * per-account resend quota. The return value is intentionally internal:
     * callers return the same generic response for every ordinary address.
     */
    @Transactional
    public boolean prepareResend(String email) {
        String normalizedEmail = EmailNormalizer.normalize(email);

        Optional<User> userResult =
                userRepository.findByEmailForUpdate(normalizedEmail);

        if (userResult.isEmpty() || userResult.get().isEmailVerified()) {
            return false;
        }

        User user = userResult.get();

        // Sample one transaction instant only after the pessimistic user lock
        // is held, and reuse it for the quota, revocation and new token.
        Instant now = clock.instant();

        long recentRequestCount = tokenRepository
                .countByUser_IdAndCreatedAtGreaterThanEqual(
                        user.getId(),
                        now.minus(RESEND_WINDOW)
                );

        if (recentRequestCount >= MAX_TOKEN_REQUESTS_PER_WINDOW) {
            return false;
        }

        tokenRepository.revokeAllActiveByUserId(user.getId(), now);
        outboxRepository.cancelUnfinishedByUserId(user.getId());

        EmailVerificationToken savedToken = createPendingToken(user, now);
        enqueueOutbox(savedToken, normalizedEmail, now);
        return true;
    }

    static String pendingTokenHash(UUID tokenId) {
        return PENDING_TOKEN_HASH_PREFIX + tokenId;
    }

    private EmailVerificationToken createPendingToken(
            User user,
            Instant now
    ) {
        UUID tokenId = UUID.randomUUID();
        EmailVerificationToken token = EmailVerificationToken.builder()
                .id(tokenId)
                .user(user)
                .tokenHash(pendingTokenHash(tokenId))
                .expiresAt(now.plus(OTP_VALIDITY))
                .attemptCount(0)
                .createdAt(now)
                .build();
        return tokenRepository.saveAndFlush(token);
    }

    private void enqueueOutbox(
            EmailVerificationToken token,
            String normalizedEmail,
            Instant now
    ) {
        EmailDeliveryOutbox outbox = EmailDeliveryOutbox.builder()
                .id(UUID.randomUUID())
                .token(token)
                .recipientEmail(normalizedEmail)
                .status(EmailDeliveryStatus.PENDING)
                .attemptCount(0)
                .createdAt(now)
                .nextAttemptAt(now)
                .build();
        outboxRepository.saveAndFlush(outbox);
    }

    private void cancelUnfinishedOutbox(UUID tokenId) {
        outboxRepository.cancelUnfinishedByTokenId(
                tokenId,
                EmailDeliveryStatus.CANCELLED,
                UNFINISHED_OUTBOX_STATUSES
        );
    }

    public record VerificationOutcome(
            boolean verified,
            String email
    ) {

        public static VerificationOutcome invalid() {
            return new VerificationOutcome(false, null);
        }

        public static VerificationOutcome success(String email) {
            return new VerificationOutcome(true, email);
        }
    }
}
