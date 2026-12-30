package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.config.v2.EmailConfig;
import com.remosens.geospatials.config.v2.VerificationConfig;
import com.remosens.geospatials.dto.v2.request.RegistrationRequest;
import com.remosens.geospatials.entity.v2.EmailDeliveryOutbox;
import com.remosens.geospatials.entity.v2.EmailVerificationToken;
import com.remosens.geospatials.entity.v2.User;
import com.remosens.geospatials.enums.v2.AccountType;
import com.remosens.geospatials.enums.v2.EmailDeliveryStatus;
import com.remosens.geospatials.exception.v2.DuplicateResourceException;
import com.remosens.geospatials.repository.v2.EmailDeliveryOutboxRepository;
import com.remosens.geospatials.repository.v2.EmailVerificationTokenRepository;
import com.remosens.geospatials.repository.v2.UserRepository;
import com.remosens.geospatials.security.v2.OtpHashService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VerificationTransactionServiceTest {

    private static final Instant NOW =
            Instant.parse("2026-01-15T10:00:00Z");
    private static final String TEST_SECRET =
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=";

    @Mock
    private UserRepository userRepository;

    @Mock
    private EmailVerificationTokenRepository tokenRepository;

    @Mock
    private EmailDeliveryOutboxRepository outboxRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private OtpHashService otpHashService;
    private VerificationTransactionService service;

    @BeforeEach
    void setUp() {
        VerificationConfig verificationConfig = new VerificationConfig();
        verificationConfig.setOtpHashSecret(TEST_SECRET);
        otpHashService = new OtpHashService(
                verificationConfig,
                new EmailConfig()
        );
        service = new VerificationTransactionService(
                userRepository,
                tokenRepository,
                outboxRepository,
                passwordEncoder,
                otpHashService,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void registrationEncodesBeforeLookupStoresPlaceholderTokenAndEnqueuesOutbox() {
        String rawPassword = "test-password-123";
        String encodedPassword = "$2a$10$test-only-bcrypt-encoded-value";
        UUID userId = UUID.randomUUID();

        when(passwordEncoder.encode(rawPassword)).thenReturn(encodedPassword);
        when(userRepository.existsByEmail("person@example.com"))
                .thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class)))
                .thenAnswer(invocation -> {
                    User saved = invocation.getArgument(0);
                    saved.setId(userId);
                    saved.setCreatedAt(NOW);
                    return saved;
                });
        when(tokenRepository.saveAndFlush(any(EmailVerificationToken.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(outboxRepository.saveAndFlush(any(EmailDeliveryOutbox.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RegistrationRequest request = new RegistrationRequest(
                "  Test Person  ",
                "  Person@Example.COM  ",
                rawPassword,
                "  +919876543210  ",
                AccountType.LEARNER
        );

        assertTrue(service.registerUser(request));

        InOrder order = inOrder(passwordEncoder, userRepository);
        order.verify(passwordEncoder).encode(rawPassword);
        order.verify(userRepository).existsByEmail("person@example.com");

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        User persistedUser = userCaptor.getValue();
        assertEquals("Test Person", persistedUser.getFullName());
        assertEquals("person@example.com", persistedUser.getEmail());
        assertEquals(encodedPassword, persistedUser.getPasswordHash());
        assertNotEquals(rawPassword, persistedUser.getPasswordHash());
        assertEquals("+919876543210", persistedUser.getMobileNumber());
        assertEquals(AccountType.LEARNER, persistedUser.getAccountType());
        assertFalse(persistedUser.isEmailVerified());

        ArgumentCaptor<EmailVerificationToken> tokenCaptor =
                ArgumentCaptor.forClass(EmailVerificationToken.class);
        verify(tokenRepository).saveAndFlush(tokenCaptor.capture());
        EmailVerificationToken persistedToken = tokenCaptor.getValue();
        UUID tokenId = persistedToken.getId();
        assertNotNull(tokenId);
        assertEquals(persistedUser, persistedToken.getUser());
        assertEquals(
                VerificationTransactionService.pendingTokenHash(tokenId),
                persistedToken.getTokenHash()
        );
        assertFalse(persistedToken.getTokenHash().matches("[0-9a-f]{64}"));
        assertFalse(otpHashService.matches(
                "person@example.com",
                "123456",
                tokenId,
                persistedToken.getTokenHash()
        ));
        assertEquals(NOW.plus(Duration.ofMinutes(10)),
                persistedToken.getExpiresAt());
        assertEquals(0, persistedToken.getAttemptCount());
        assertEquals(NOW, persistedToken.getCreatedAt());

        ArgumentCaptor<EmailDeliveryOutbox> outboxCaptor =
                ArgumentCaptor.forClass(EmailDeliveryOutbox.class);
        verify(outboxRepository).saveAndFlush(outboxCaptor.capture());
        EmailDeliveryOutbox outbox = outboxCaptor.getValue();
        assertNotNull(outbox.getId());
        assertEquals(persistedToken, outbox.getToken());
        assertEquals("person@example.com", outbox.getRecipientEmail());
        assertEquals(EmailDeliveryStatus.PENDING, outbox.getStatus());
        assertEquals(0, outbox.getAttemptCount());
        assertEquals(NOW, outbox.getCreatedAt());
        assertEquals(NOW, outbox.getNextAttemptAt());
        assertNull(outbox.getClaimedAt());
        assertNull(outbox.getClaimToken());
        assertNull(outbox.getSentAt());
    }

    @Test
    void registrationHashesPasswordForExistingEmailButCreatesNothing() {
        String rawPassword = "test-password-123";
        when(passwordEncoder.encode(rawPassword))
                .thenReturn("$2a$10$test-only-bcrypt-encoded-value");
        when(userRepository.existsByEmail("person@example.com"))
                .thenReturn(true);

        assertFalse(service.registerUser(new RegistrationRequest(
                "Test Person",
                " PERSON@Example.com ",
                rawPassword,
                "+919876543210",
                AccountType.LEARNER
        )));

        InOrder order = inOrder(passwordEncoder, userRepository);
        order.verify(passwordEncoder).encode(rawPassword);
        order.verify(userRepository).existsByEmail("person@example.com");
        verify(userRepository, never()).saveAndFlush(any(User.class));
        verifyNoInteractions(tokenRepository);
        verifyNoInteractions(outboxRepository);
    }

    @Test
    void registrationMapsDatabaseUniquenessRaceToDuplicateResource() {
        when(passwordEncoder.encode("test-password-123"))
                .thenReturn("$2a$10$test-only-bcrypt-encoded-value");
        when(userRepository.existsByEmail("person@example.com"))
                .thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class)))
                .thenThrow(new DataIntegrityViolationException(
                        "duplicate email detail"
                ));

        RegistrationRequest request = new RegistrationRequest(
                "Test Person",
                "person@example.com",
                "test-password-123",
                "+919876543210",
                AccountType.LEARNER
        );

        DuplicateResourceException exception = assertThrows(
                DuplicateResourceException.class,
                () -> service.registerUser(request)
        );

        assertEquals(
                "Registration conflicts with an existing account",
                exception.getMessage()
        );
        verifyNoInteractions(tokenRepository);
        verifyNoInteractions(outboxRepository);
    }

    @Test
    void verificationAcceptsCorrectOtpOnceAndCancelsUnfinishedOutbox() {
        User user = unverifiedUser();
        EmailVerificationToken token = activeToken(user, "123456");
        when(userRepository.findByEmailForUpdate("person@example.com"))
                .thenReturn(Optional.of(user));
        when(tokenRepository.findActiveByUserIdForUpdate(user.getId()))
                .thenReturn(Optional.of(token));

        VerificationTransactionService.VerificationOutcome outcome =
                service.verifyEmail(" Person@Example.COM ", "123456");

        assertTrue(outcome.verified());
        assertEquals("person@example.com", outcome.email());
        assertTrue(user.isEmailVerified());
        assertEquals(NOW, token.getUsedAt());
        assertNull(token.getRevokedAt());
        assertEquals(0, token.getAttemptCount());
        verify(tokenRepository).save(token);
        verify(userRepository).save(user);
        verify(outboxRepository).cancelUnfinishedByTokenId(
                token.getId(),
                EmailDeliveryStatus.CANCELLED,
                List.of(
                        EmailDeliveryStatus.PENDING,
                        EmailDeliveryStatus.PROCESSING
                )
        );
    }

    @Test
    void verificationRejectsIncorrectOtpIncrementsAttemptsAndRevokesAfterFiveFailures() {
        User user = unverifiedUser();
        EmailVerificationToken token = activeToken(user, "123456");
        when(userRepository.findByEmailForUpdate("person@example.com"))
                .thenReturn(Optional.of(user));
        when(tokenRepository.findActiveByUserIdForUpdate(user.getId()))
                .thenReturn(Optional.of(token));

        for (int attempt = 1; attempt <= 5; attempt++) {
            VerificationTransactionService.VerificationOutcome outcome =
                    service.verifyEmail("person@example.com", "000000");

            assertFalse(outcome.verified());
            assertEquals(attempt, token.getAttemptCount());
            assertFalse(user.isEmailVerified());
            assertNull(token.getUsedAt());
            if (attempt < 5) {
                assertNull(token.getRevokedAt());
            } else {
                assertEquals(NOW, token.getRevokedAt());
            }
        }

        VerificationTransactionService.VerificationOutcome sixth =
                service.verifyEmail("person@example.com", "000000");

        assertFalse(sixth.verified());
        assertEquals(5, token.getAttemptCount());
        assertEquals(NOW, token.getRevokedAt());
        assertFalse(user.isEmailVerified());
        verify(outboxRepository).cancelUnfinishedByTokenId(
                token.getId(),
                EmailDeliveryStatus.CANCELLED,
                List.of(
                        EmailDeliveryStatus.PENDING,
                        EmailDeliveryStatus.PROCESSING
                )
        );
    }

    @Test
    void verificationAllowsCorrectOtpBeforeAttemptLimitIsReached() {
        User user = unverifiedUser();
        EmailVerificationToken token = activeToken(user, "123456");
        token.setAttemptCount(4);
        when(userRepository.findByEmailForUpdate("person@example.com"))
                .thenReturn(Optional.of(user));
        when(tokenRepository.findActiveByUserIdForUpdate(user.getId()))
                .thenReturn(Optional.of(token));

        VerificationTransactionService.VerificationOutcome outcome =
                service.verifyEmail("person@example.com", "123456");

        assertTrue(outcome.verified());
        assertTrue(user.isEmailVerified());
        assertEquals(NOW, token.getUsedAt());
        assertNull(token.getRevokedAt());
    }

    @Test
    void verificationRejectsExpiredOtpAndCancelsOutboxWithoutVerifyingUser() {
        User user = unverifiedUser();
        EmailVerificationToken token = activeToken(user, "123456");
        token.setExpiresAt(NOW);
        when(userRepository.findByEmailForUpdate("person@example.com"))
                .thenReturn(Optional.of(user));
        when(tokenRepository.findActiveByUserIdForUpdate(user.getId()))
                .thenReturn(Optional.of(token));

        VerificationTransactionService.VerificationOutcome outcome =
                service.verifyEmail("person@example.com", "123456");

        assertFalse(outcome.verified());
        assertFalse(user.isEmailVerified());
        assertNull(token.getUsedAt());
        assertEquals(NOW, token.getRevokedAt());
        assertEquals(0, token.getAttemptCount());
        verify(tokenRepository).save(token);
        verify(outboxRepository).cancelUnfinishedByTokenId(
                token.getId(),
                EmailDeliveryStatus.CANCELLED,
                List.of(
                        EmailDeliveryStatus.PENDING,
                        EmailDeliveryStatus.PROCESSING
                )
        );
    }

    @Test
    void verificationRejectsReusedOtpAfterSuccessfulUse() {
        User user = unverifiedUser();
        EmailVerificationToken token = activeToken(user, "123456");
        when(userRepository.findByEmailForUpdate("person@example.com"))
                .thenReturn(Optional.of(user));
        when(tokenRepository.findActiveByUserIdForUpdate(user.getId()))
                .thenReturn(Optional.of(token));

        assertTrue(service.verifyEmail(
                "person@example.com",
                "123456"
        ).verified());

        VerificationTransactionService.VerificationOutcome reused =
                service.verifyEmail("person@example.com", "123456");

        assertFalse(reused.verified());
        assertTrue(user.isEmailVerified());
        assertEquals(NOW, token.getUsedAt());
        assertEquals(0, token.getAttemptCount());
    }

    @Test
    void verificationRejectsRevokedAndMissingActiveTokens() {
        User user = unverifiedUser();
        EmailVerificationToken revoked = activeToken(user, "123456");
        revoked.setRevokedAt(NOW.minusSeconds(1));
        when(userRepository.findByEmailForUpdate("person@example.com"))
                .thenReturn(Optional.of(user));
        when(tokenRepository.findActiveByUserIdForUpdate(user.getId()))
                .thenReturn(Optional.of(revoked));

        assertFalse(service.verifyEmail(
                "person@example.com",
                "123456"
        ).verified());
        assertFalse(user.isEmailVerified());
        assertNull(revoked.getUsedAt());
        assertEquals(NOW.minusSeconds(1), revoked.getRevokedAt());
        assertEquals(0, revoked.getAttemptCount());

        when(tokenRepository.findActiveByUserIdForUpdate(user.getId()))
                .thenReturn(Optional.empty());
        assertFalse(service.verifyEmail(
                "person@example.com",
                "123456"
        ).verified());
    }

    @Test
    void verificationGivesSameGenericFailureForUnknownAndAlreadyVerifiedAccounts() {
        when(userRepository.findByEmailForUpdate("unknown@example.com"))
                .thenReturn(Optional.empty());

        VerificationTransactionService.VerificationOutcome unknown =
                service.verifyEmail("unknown@example.com", "123456");

        assertFalse(unknown.verified());
        assertNull(unknown.email());
        verifyNoInteractions(tokenRepository);

        User verifiedUser = unverifiedUser();
        verifiedUser.setEmailVerified(true);
        when(userRepository.findByEmailForUpdate("person@example.com"))
                .thenReturn(Optional.of(verifiedUser));

        VerificationTransactionService.VerificationOutcome alreadyVerified =
                service.verifyEmail("person@example.com", "123456");

        assertFalse(alreadyVerified.verified());
        assertNull(alreadyVerified.email());
        verify(tokenRepository, never()).findActiveByUserIdForUpdate(
                verifiedUser.getId()
        );
    }

    @Test
    void resendRevokesPreviousTokenCancelsPendingOutboxAndEnqueuesFreshToken() {
        User user = unverifiedUser();
        when(userRepository.findByEmailForUpdate("person@example.com"))
                .thenReturn(Optional.of(user));
        when(tokenRepository.countByUser_IdAndCreatedAtGreaterThanEqual(
                user.getId(),
                NOW.minus(Duration.ofHours(1))
        )).thenReturn(1L);
        when(tokenRepository.saveAndFlush(any(EmailVerificationToken.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(outboxRepository.saveAndFlush(any(EmailDeliveryOutbox.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertTrue(service.prepareResend(" Person@Example.COM "));

        verify(tokenRepository).revokeAllActiveByUserId(user.getId(), NOW);
        verify(outboxRepository).cancelUnfinishedByUserId(user.getId());

        ArgumentCaptor<EmailVerificationToken> captor =
                ArgumentCaptor.forClass(EmailVerificationToken.class);
        verify(tokenRepository).saveAndFlush(captor.capture());
        EmailVerificationToken newToken = captor.getValue();
        UUID newTokenId = newToken.getId();
        assertNotNull(newTokenId);
        assertEquals(
                VerificationTransactionService.pendingTokenHash(newTokenId),
                newToken.getTokenHash()
        );
        assertEquals(NOW.plus(Duration.ofMinutes(10)),
                newToken.getExpiresAt());
        assertEquals(0, newToken.getAttemptCount());
        assertEquals(NOW, newToken.getCreatedAt());

        ArgumentCaptor<EmailDeliveryOutbox> outboxCaptor =
                ArgumentCaptor.forClass(EmailDeliveryOutbox.class);
        verify(outboxRepository).saveAndFlush(outboxCaptor.capture());
        EmailDeliveryOutbox outbox = outboxCaptor.getValue();
        assertEquals(newToken, outbox.getToken());
        assertEquals("person@example.com", outbox.getRecipientEmail());
        assertEquals(EmailDeliveryStatus.PENDING, outbox.getStatus());
        assertEquals(NOW, outbox.getCreatedAt());
        assertEquals(NOW, outbox.getNextAttemptAt());
    }

    @Test
    void resendReturnsFalseForUnknownOrAlreadyVerifiedAccountWithoutWrites() {
        when(userRepository.findByEmailForUpdate("unknown@example.com"))
                .thenReturn(Optional.empty());

        assertFalse(service.prepareResend("unknown@example.com"));
        verifyNoInteractions(tokenRepository);
        verifyNoInteractions(outboxRepository);

        User verifiedUser = unverifiedUser();
        verifiedUser.setEmailVerified(true);
        when(userRepository.findByEmailForUpdate("person@example.com"))
                .thenReturn(Optional.of(verifiedUser));

        assertFalse(service.prepareResend("person@example.com"));
        verifyNoInteractions(tokenRepository);
        verifyNoInteractions(outboxRepository);
    }

    @Test
    void resendHourlyLimitReturnsFalseWithoutRotatingTokenOrEnqueuing() {
        User user = unverifiedUser();
        when(userRepository.findByEmailForUpdate("person@example.com"))
                .thenReturn(Optional.of(user));
        when(tokenRepository.countByUser_IdAndCreatedAtGreaterThanEqual(
                user.getId(),
                NOW.minus(Duration.ofHours(1))
        )).thenReturn(5L);

        assertFalse(service.prepareResend("person@example.com"));

        verify(tokenRepository, never()).revokeAllActiveByUserId(any(), any());
        verify(tokenRepository, never()).saveAndFlush(any());
        verifyNoInteractions(outboxRepository);
    }

    @Test
    void verificationSamplesClockAfterPessimisticLocksAreAcquired() {
        Instant afterLocks = NOW.plusSeconds(30);
        MutableClock mutableClock = new MutableClock(NOW);
        VerificationTransactionService timedService = serviceWith(mutableClock);
        User user = unverifiedUser();
        EmailVerificationToken token = activeToken(user, "123456");

        when(userRepository.findByEmailForUpdate("person@example.com"))
                .thenReturn(Optional.of(user));
        when(tokenRepository.findActiveByUserIdForUpdate(user.getId()))
                .thenAnswer(invocation -> {
                    mutableClock.set(afterLocks);
                    return Optional.of(token);
                });

        VerificationTransactionService.VerificationOutcome outcome =
                timedService.verifyEmail("person@example.com", "123456");

        assertTrue(outcome.verified());
        assertEquals(afterLocks, token.getUsedAt());
        assertNull(token.getRevokedAt());
    }

    @Test
    void resendSamplesClockAfterPessimisticLockAndUsesOneInstant() {
        Instant afterLock = NOW.plusSeconds(45);
        MutableClock mutableClock = new MutableClock(NOW);
        VerificationTransactionService timedService = serviceWith(mutableClock);
        User user = unverifiedUser();

        when(userRepository.findByEmailForUpdate("person@example.com"))
                .thenAnswer(invocation -> {
                    mutableClock.set(afterLock);
                    return Optional.of(user);
                });
        when(tokenRepository.countByUser_IdAndCreatedAtGreaterThanEqual(
                user.getId(),
                afterLock.minus(Duration.ofHours(1))
        )).thenReturn(1L);
        when(tokenRepository.saveAndFlush(any(EmailVerificationToken.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(outboxRepository.saveAndFlush(any(EmailDeliveryOutbox.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertTrue(timedService.prepareResend("person@example.com"));

        verify(tokenRepository).revokeAllActiveByUserId(user.getId(), afterLock);
        ArgumentCaptor<EmailVerificationToken> captor =
                ArgumentCaptor.forClass(EmailVerificationToken.class);
        verify(tokenRepository).saveAndFlush(captor.capture());
        EmailVerificationToken newToken = captor.getValue();
        assertEquals(afterLock, newToken.getCreatedAt());
        assertEquals(afterLock.plus(Duration.ofMinutes(10)),
                newToken.getExpiresAt());

        ArgumentCaptor<EmailDeliveryOutbox> outboxCaptor =
                ArgumentCaptor.forClass(EmailDeliveryOutbox.class);
        verify(outboxRepository).saveAndFlush(outboxCaptor.capture());
        assertEquals(afterLock, outboxCaptor.getValue().getCreatedAt());
        assertEquals(afterLock, outboxCaptor.getValue().getNextAttemptAt());
    }

    private User unverifiedUser() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .fullName("Test Person")
                .email("person@example.com")
                .passwordHash("$2a$10$test-only-bcrypt-encoded-value")
                .mobileNumber("+919876543210")
                .accountType(AccountType.LEARNER)
                .emailVerified(false)
                .build();
        user.setCreatedAt(NOW.minusSeconds(60));
        return user;
    }

    private EmailVerificationToken activeToken(User user, String otp) {
        UUID tokenId = UUID.randomUUID();
        return EmailVerificationToken.builder()
                .id(tokenId)
                .user(user)
                .tokenHash(otpHashService.hash(
                        user.getEmail(),
                        otp,
                        tokenId
                ))
                .expiresAt(NOW.plus(Duration.ofMinutes(10)))
                .attemptCount(0)
                .createdAt(NOW)
                .build();
    }

    private VerificationTransactionService serviceWith(Clock clock) {
        return new VerificationTransactionService(
                userRepository,
                tokenRepository,
                outboxRepository,
                passwordEncoder,
                otpHashService,
                clock
        );
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void set(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
