package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.config.v2.EmailConfig;
import com.remosens.geospatials.config.v2.VerificationConfig;
import com.remosens.geospatials.entity.v2.EmailDeliveryOutbox;
import com.remosens.geospatials.entity.v2.EmailVerificationToken;
import com.remosens.geospatials.enums.v2.EmailDeliveryStatus;
import com.remosens.geospatials.repository.v2.EmailDeliveryOutboxRepository;
import com.remosens.geospatials.repository.v2.EmailVerificationTokenRepository;
import com.remosens.geospatials.security.v2.OtpGenerator;
import com.remosens.geospatials.security.v2.OtpHashService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VerificationOutboxTransactionServiceTest {

    private static final Instant NOW =
            Instant.parse("2026-01-15T10:00:00Z");
    private static final String TEST_SECRET =
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=";

    @Mock
    private EmailDeliveryOutboxRepository outboxRepository;

    @Mock
    private EmailVerificationTokenRepository tokenRepository;

    @Mock
    private OtpGenerator otpGenerator;

    private OtpHashService otpHashService;
    private VerificationOutboxTransactionService service;

    @BeforeEach
    void setUp() {
        VerificationConfig verificationConfig = new VerificationConfig();
        verificationConfig.setOtpHashSecret(TEST_SECRET);
        otpHashService = new OtpHashService(
                verificationConfig,
                new EmailConfig()
        );
        service = new VerificationOutboxTransactionService(
                outboxRepository,
                tokenRepository,
                otpGenerator,
                otpHashService
        );
    }

    @Test
    void claimReturnsNullWhenRowCannotBeClaimed() {
        UUID outboxId = UUID.randomUUID();
        when(outboxRepository.claim(
                eq(outboxId),
                eq(EmailDeliveryStatus.PENDING),
                eq(EmailDeliveryStatus.PROCESSING),
                any(UUID.class),
                eq(NOW)
        )).thenReturn(0);

        assertNull(service.claim(outboxId, NOW));
        verify(outboxRepository, never()).findById(any());
    }

    @Test
    void claimReturnsFreshClaimedOutboxWhenConditionalUpdateSucceeds() {
        UUID outboxId = UUID.randomUUID();
        UUID tokenId = UUID.randomUUID();
        AtomicReference<UUID> generatedClaim = new AtomicReference<>();
        when(outboxRepository.claim(
                eq(outboxId),
                eq(EmailDeliveryStatus.PENDING),
                eq(EmailDeliveryStatus.PROCESSING),
                any(UUID.class),
                eq(NOW)
        )).thenAnswer(invocation -> {
            generatedClaim.set(invocation.getArgument(3));
            return 1;
        });
        when(outboxRepository.findById(outboxId)).thenAnswer(invocation -> {
            EmailVerificationToken token = EmailVerificationToken.builder()
                    .id(tokenId)
                    .tokenHash("pending:" + tokenId)
                    .build();
            EmailDeliveryOutbox row = EmailDeliveryOutbox.builder()
                    .id(outboxId)
                    .token(token)
                    .recipientEmail("person@example.com")
                    .status(EmailDeliveryStatus.PROCESSING)
                    .attemptCount(1)
                    .createdAt(NOW)
                    .nextAttemptAt(NOW)
                    .claimedAt(NOW)
                    .claimToken(generatedClaim.get())
                    .build();
            return Optional.of(row);
        });

        VerificationOutboxTransactionService.ClaimedOutbox claim =
                service.claim(outboxId, NOW);

        assertNotNull(claim);
        assertEquals(outboxId, claim.outboxId());
        assertEquals(tokenId, claim.tokenId());
        assertEquals("person@example.com", claim.recipientEmail());
        assertEquals(1, claim.attemptCount());
        assertEquals(generatedClaim.get(), claim.claimToken());
        assertFalse(claim.toString().contains("person@example.com"));
        assertTrue(claim.toString().contains("recipientEmail=<redacted>"));
    }

    @Test
    void prepareGeneratesOtpUpdatesTokenHashAndReturnsRedactedDelivery() {
        UUID outboxId = UUID.randomUUID();
        UUID tokenId = UUID.randomUUID();
        EmailVerificationToken token = activeToken(tokenId);
        EmailDeliveryOutbox row = processingOutbox(
                outboxId,
                token,
                "person@example.com"
        );
        VerificationOutboxTransactionService.ClaimedOutbox claim =
                claim(outboxId, tokenId, row.getClaimToken());

        when(outboxRepository.findById(outboxId)).thenReturn(Optional.of(row));
        when(tokenRepository.findByIdForUpdate(tokenId))
                .thenReturn(Optional.of(token));
        when(otpGenerator.generate()).thenReturn("246810");

        VerificationOutboxTransactionService.PreparedDelivery delivery =
                service.prepare(claim, NOW);

        assertNotNull(delivery);
        assertEquals(outboxId, delivery.outboxId());
        assertEquals("person@example.com", delivery.recipientEmail());
        assertEquals("246810", delivery.otp());
        assertTrue(otpHashService.matches(
                "person@example.com",
                "246810",
                tokenId,
                token.getTokenHash()
        ));
        verify(tokenRepository).saveAndFlush(token);
        assertFalse(delivery.toString().contains("246810"));
        assertFalse(delivery.toString().contains("person@example.com"));
        assertTrue(delivery.toString().contains("otp=<redacted>"));
    }

    @Test
    void prepareCancelsOutboxAndRevokesExpiredTokenWithoutGeneratingOtp() {
        UUID outboxId = UUID.randomUUID();
        UUID tokenId = UUID.randomUUID();
        EmailVerificationToken token = activeToken(tokenId);
        token.setExpiresAt(NOW);
        EmailDeliveryOutbox row = processingOutbox(
                outboxId,
                token,
                "person@example.com"
        );
        VerificationOutboxTransactionService.ClaimedOutbox claim =
                claim(outboxId, tokenId, row.getClaimToken());

        when(outboxRepository.findById(outboxId)).thenReturn(Optional.of(row));
        when(tokenRepository.findByIdForUpdate(tokenId))
                .thenReturn(Optional.of(token));

        assertNull(service.prepare(claim, NOW));

        assertEquals(NOW, token.getRevokedAt());
        assertFalse(otpHashService.matches(
                "person@example.com",
                "246810",
                tokenId,
                token.getTokenHash()
        ));
        verify(tokenRepository).save(token);
        verify(outboxRepository).releaseClaim(
                outboxId,
                EmailDeliveryStatus.PROCESSING,
                claim.claimToken(),
                EmailDeliveryStatus.CANCELLED,
                NOW
        );
        verifyNoInteractions(otpGenerator);
    }

    @Test
    void prepareCancelsOutboxForUsedOrRevokedToken() {
        UUID outboxId = UUID.randomUUID();
        UUID tokenId = UUID.randomUUID();
        EmailVerificationToken token = activeToken(tokenId);
        token.setUsedAt(NOW.minusSeconds(1));
        EmailDeliveryOutbox row = processingOutbox(
                outboxId,
                token,
                "person@example.com"
        );
        VerificationOutboxTransactionService.ClaimedOutbox claim =
                claim(outboxId, tokenId, row.getClaimToken());

        when(outboxRepository.findById(outboxId)).thenReturn(Optional.of(row));
        when(tokenRepository.findByIdForUpdate(tokenId))
                .thenReturn(Optional.of(token));

        assertNull(service.prepare(claim, NOW));
        verify(outboxRepository).releaseClaim(
                outboxId,
                EmailDeliveryStatus.PROCESSING,
                claim.claimToken(),
                EmailDeliveryStatus.CANCELLED,
                NOW
        );
        verifyNoInteractions(otpGenerator);
    }

    @Test
    void prepareReturnsNullWhenRowIsNoLongerOwnedByThisClaim() {
        UUID outboxId = UUID.randomUUID();
        UUID tokenId = UUID.randomUUID();
        EmailDeliveryOutbox row = processingOutbox(
                outboxId,
                activeToken(tokenId),
                "person@example.com"
        );
        row.setClaimToken(UUID.randomUUID());
        VerificationOutboxTransactionService.ClaimedOutbox claim =
                claim(outboxId, tokenId, UUID.randomUUID());
        when(outboxRepository.findById(outboxId)).thenReturn(Optional.of(row));

        assertNull(service.prepare(claim, NOW));
        verify(tokenRepository, never()).findByIdForUpdate(any());
        verifyNoInteractions(otpGenerator);
    }

    @Test
    void markSentCompletesOnlyMatchingClaim() {
        UUID outboxId = UUID.randomUUID();
        UUID claimToken = UUID.randomUUID();
        VerificationOutboxTransactionService.PreparedDelivery delivery =
                new VerificationOutboxTransactionService.PreparedDelivery(
                        outboxId,
                        claimToken,
                        "person@example.com",
                        "246810"
                );

        service.markSent(delivery, NOW);

        verify(outboxRepository).markSent(
                outboxId,
                EmailDeliveryStatus.PROCESSING,
                claimToken,
                EmailDeliveryStatus.SENT,
                NOW
        );
    }

    @Test
    void markFailedSchedulesBoundedBackoffBeforeDeadLettering() {
        UUID outboxId = UUID.randomUUID();
        UUID tokenId = UUID.randomUUID();
        VerificationOutboxTransactionService.ClaimedOutbox firstAttempt =
                new VerificationOutboxTransactionService.ClaimedOutbox(
                        outboxId,
                        tokenId,
                        "person@example.com",
                        UUID.randomUUID(),
                        1
                );
        when(outboxRepository.releaseClaim(
                outboxId,
                EmailDeliveryStatus.PROCESSING,
                firstAttempt.claimToken(),
                EmailDeliveryStatus.PENDING,
                NOW.plus(Duration.ofSeconds(30))
        )).thenReturn(1);

        service.markFailed(firstAttempt, NOW);

        verify(outboxRepository).releaseClaim(
                outboxId,
                EmailDeliveryStatus.PROCESSING,
                firstAttempt.claimToken(),
                EmailDeliveryStatus.PENDING,
                NOW.plus(Duration.ofSeconds(30))
        );
        verify(tokenRepository, never()).revokeIfActive(any(), any());

        VerificationOutboxTransactionService.ClaimedOutbox lastAttempt =
                new VerificationOutboxTransactionService.ClaimedOutbox(
                        outboxId,
                        tokenId,
                        "person@example.com",
                        UUID.randomUUID(),
                        5
                );
        when(outboxRepository.releaseClaim(
                outboxId,
                EmailDeliveryStatus.PROCESSING,
                lastAttempt.claimToken(),
                EmailDeliveryStatus.DEAD,
                NOW
        )).thenReturn(1);

        service.markFailed(lastAttempt, NOW);

        verify(outboxRepository).releaseClaim(
                outboxId,
                EmailDeliveryStatus.PROCESSING,
                lastAttempt.claimToken(),
                EmailDeliveryStatus.DEAD,
                NOW
        );
        verify(tokenRepository).revokeIfActive(tokenId, NOW);
    }

    @Test
    void markFailedDoesNotRevokeTokenWhenClaimWasAlreadyCancelled() {
        UUID outboxId = UUID.randomUUID();
        UUID tokenId = UUID.randomUUID();
        VerificationOutboxTransactionService.ClaimedOutbox claim =
                new VerificationOutboxTransactionService.ClaimedOutbox(
                        outboxId,
                        tokenId,
                        "person@example.com",
                        UUID.randomUUID(),
                        5
                );
        when(outboxRepository.releaseClaim(
                outboxId,
                EmailDeliveryStatus.PROCESSING,
                claim.claimToken(),
                EmailDeliveryStatus.DEAD,
                NOW
        )).thenReturn(0);

        service.markFailed(claim, NOW);

        verify(tokenRepository, never()).revokeIfActive(any(), any());
    }

    @Test
    void recoverStaleClaimsReleasesOnlyExpiredProcessingLeases() {
        Instant staleBefore = NOW.minus(Duration.ofMinutes(2));
        when(outboxRepository.recoverStaleClaims(
                EmailDeliveryStatus.PROCESSING,
                EmailDeliveryStatus.PENDING,
                staleBefore,
                NOW
        )).thenReturn(2);

        assertEquals(2, service.recoverStaleClaims(staleBefore, NOW));
    }

    @Test
    void backoffIsBounded() {
        assertEquals(Duration.ofSeconds(30), VerificationOutboxTransactionService.backoffFor(1));
        assertEquals(Duration.ofSeconds(60), VerificationOutboxTransactionService.backoffFor(2));
        assertEquals(Duration.ofSeconds(120), VerificationOutboxTransactionService.backoffFor(3));
        assertEquals(Duration.ofSeconds(240), VerificationOutboxTransactionService.backoffFor(4));
        assertEquals(Duration.ofMinutes(5), VerificationOutboxTransactionService.backoffFor(10));
        assertEquals(Duration.ofMinutes(5), VerificationOutboxTransactionService.backoffFor(100));
    }

    private static VerificationOutboxTransactionService.ClaimedOutbox claim(
            UUID outboxId,
            UUID tokenId,
            UUID claimToken
    ) {
        return new VerificationOutboxTransactionService.ClaimedOutbox(
                outboxId,
                tokenId,
                "person@example.com",
                claimToken,
                1
        );
    }

    private static EmailVerificationToken activeToken(UUID tokenId) {
        return EmailVerificationToken.builder()
                .id(tokenId)
                .tokenHash("pending:" + tokenId)
                .expiresAt(NOW.plus(Duration.ofMinutes(10)))
                .attemptCount(0)
                .createdAt(NOW)
                .build();
    }

    private static EmailDeliveryOutbox processingOutbox(
            UUID outboxId,
            EmailVerificationToken token,
            String recipient
    ) {
        return EmailDeliveryOutbox.builder()
                .id(outboxId)
                .token(token)
                .recipientEmail(recipient)
                .status(EmailDeliveryStatus.PROCESSING)
                .attemptCount(1)
                .createdAt(NOW)
                .nextAttemptAt(NOW)
                .claimedAt(NOW)
                .claimToken(UUID.randomUUID())
                .build();
    }
}
