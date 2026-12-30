package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.enums.v2.EmailDeliveryStatus;
import com.remosens.geospatials.exception.v2.EmailDeliveryException;
import com.remosens.geospatials.repository.v2.EmailDeliveryOutboxRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VerificationOutboxWorkerTest {

    private static final Instant NOW =
            Instant.parse("2026-01-15T10:00:00Z");
    private static final Instant STALE_BEFORE =
            NOW.minus(VerificationOutboxWorker.STALE_CLAIM_TIMEOUT);

    @Mock
    private EmailDeliveryOutboxRepository outboxRepository;

    @Mock
    private VerificationOutboxTransactionService transactionService;

    @Mock
    private VerificationEmailDispatcher emailDispatcher;

    private VerificationOutboxWorker worker;

    @BeforeEach
    void setUp() {
        worker = new VerificationOutboxWorker(
                outboxRepository,
                transactionService,
                emailDispatcher,
                Clock.fixed(NOW, ZoneOffset.UTC),
                10,
                false
        );
    }

    @Test
    void disabledDeliveryPerformsNoLookupOrDelivery() {
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(true);

        assertEquals(0, worker.processDueMessages());

        verifyNoInteractions(outboxRepository);
        verifyNoInteractions(transactionService);
        verify(emailDispatcher, never()).deliverVerificationOtp(any(), any());
    }

    @Test
    void dueMessageIsClaimedPreparedDeliveredAndMarkedSent() {
        UUID outboxId = UUID.randomUUID();
        UUID tokenId = UUID.randomUUID();
        VerificationOutboxTransactionService.ClaimedOutbox claim =
                new VerificationOutboxTransactionService.ClaimedOutbox(
                        outboxId,
                        tokenId,
                        "person@example.com",
                        UUID.randomUUID(),
                        1
                );
        VerificationOutboxTransactionService.PreparedDelivery delivery =
                new VerificationOutboxTransactionService.PreparedDelivery(
                        outboxId,
                        claim.claimToken(),
                        "person@example.com",
                        "246810"
                );
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(false);
        when(outboxRepository.findDueIds(
                EmailDeliveryStatus.PENDING,
                NOW,
                PageRequest.of(0, 10)
        )).thenReturn(List.of(outboxId));
        when(transactionService.claim(outboxId, NOW)).thenReturn(claim);
        when(transactionService.prepare(claim, NOW)).thenReturn(delivery);

        assertEquals(1, worker.processDueMessages());

        verify(transactionService).recoverStaleClaims(STALE_BEFORE, NOW);
        verify(emailDispatcher).deliverVerificationOtp(
                "person@example.com",
                "246810"
        );
        verify(transactionService).markSent(delivery, NOW);
        verify(transactionService, never()).markFailed(any(), any());
    }

    @Test
    void deliveryFailureMarksClaimFailedAndContinuesToNextRow() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        VerificationOutboxTransactionService.ClaimedOutbox firstClaim =
                claim(firstId, UUID.randomUUID());
        VerificationOutboxTransactionService.ClaimedOutbox secondClaim =
                claim(secondId, UUID.randomUUID());
        VerificationOutboxTransactionService.PreparedDelivery firstDelivery =
                delivery(firstId, firstClaim, "111111");
        VerificationOutboxTransactionService.PreparedDelivery secondDelivery =
                delivery(secondId, secondClaim, "222222");
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(false);
        when(outboxRepository.findDueIds(
                EmailDeliveryStatus.PENDING,
                NOW,
                PageRequest.of(0, 10)
        )).thenReturn(List.of(firstId, secondId));
        when(transactionService.claim(firstId, NOW)).thenReturn(firstClaim);
        when(transactionService.claim(secondId, NOW)).thenReturn(secondClaim);
        when(transactionService.prepare(firstClaim, NOW))
                .thenReturn(firstDelivery);
        when(transactionService.prepare(secondClaim, NOW))
                .thenReturn(secondDelivery);
        org.mockito.Mockito.doThrow(new EmailDeliveryException())
                .when(emailDispatcher)
                .deliverVerificationOtp(
                        firstDelivery.recipientEmail(),
                        firstDelivery.otp()
                );

        assertEquals(1, worker.processDueMessages());

        verify(transactionService).markFailed(firstClaim, NOW);
        verify(transactionService, never()).markSent(firstDelivery, NOW);
        verify(emailDispatcher).deliverVerificationOtp(
                secondDelivery.recipientEmail(),
                secondDelivery.otp()
        );
        verify(transactionService).markSent(secondDelivery, NOW);
    }

    @Test
    void unexpectedPrepareFailureReleasesClaimViaMarkFailed() {
        UUID outboxId = UUID.randomUUID();
        VerificationOutboxTransactionService.ClaimedOutbox claim =
                claim(outboxId, UUID.randomUUID());
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(false);
        when(outboxRepository.findDueIds(
                EmailDeliveryStatus.PENDING,
                NOW,
                PageRequest.of(0, 10)
        )).thenReturn(List.of(outboxId));
        when(transactionService.claim(outboxId, NOW)).thenReturn(claim);
        when(transactionService.prepare(claim, NOW))
                .thenThrow(new IllegalStateException("database detail"));

        assertEquals(0, worker.processDueMessages());

        verify(transactionService).markFailed(claim, NOW);
        verify(emailDispatcher, never()).deliverVerificationOtp(any(), any());
    }

    @Test
    void skippedClaimsAndCancelledPreparationsDeliverNothing() {
        UUID skippedId = UUID.randomUUID();
        UUID cancelledId = UUID.randomUUID();
        VerificationOutboxTransactionService.ClaimedOutbox cancelledClaim =
                claim(cancelledId, UUID.randomUUID());
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(false);
        when(outboxRepository.findDueIds(
                EmailDeliveryStatus.PENDING,
                NOW,
                PageRequest.of(0, 10)
        )).thenReturn(List.of(skippedId, cancelledId));
        when(transactionService.claim(skippedId, NOW)).thenReturn(null);
        when(transactionService.claim(cancelledId, NOW))
                .thenReturn(cancelledClaim);
        when(transactionService.prepare(cancelledClaim, NOW)).thenReturn(null);

        assertEquals(0, worker.processDueMessages());

        verify(emailDispatcher, never()).deliverVerificationOtp(any(), any());
        verify(transactionService, never()).markSent(any(), any());
        verify(transactionService, never()).markFailed(any(), any());
    }

    @Test
    void staleClaimRecoveryFailureStopsPollSafely() {
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(false);
        when(transactionService.recoverStaleClaims(STALE_BEFORE, NOW))
                .thenThrow(new IllegalStateException("database unavailable"));

        assertEquals(0, worker.processDueMessages());

        verifyNoInteractions(outboxRepository);
        verify(emailDispatcher, never()).deliverVerificationOtp(any(), any());
    }

    @Test
    void disabledSchedulerDoesNotPoll() {
        worker.poll();

        verifyNoInteractions(outboxRepository);
        verifyNoInteractions(transactionService);
        verifyNoInteractions(emailDispatcher);
    }

    @Test
    void enabledSchedulerPollsOnce() {
        VerificationOutboxWorker enabledWorker = new VerificationOutboxWorker(
                outboxRepository,
                transactionService,
                emailDispatcher,
                Clock.fixed(NOW, ZoneOffset.UTC),
                10,
                true
        );
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(true);

        enabledWorker.poll();

        verify(emailDispatcher).isDeliveryDisabled();
    }

    private static VerificationOutboxTransactionService.ClaimedOutbox claim(
            UUID outboxId,
            UUID tokenId
    ) {
        return new VerificationOutboxTransactionService.ClaimedOutbox(
                outboxId,
                tokenId,
                "person@example.com",
                UUID.randomUUID(),
                1
        );
    }

    private static VerificationOutboxTransactionService.PreparedDelivery delivery(
            UUID outboxId,
            VerificationOutboxTransactionService.ClaimedOutbox claim,
            String otp
    ) {
        return new VerificationOutboxTransactionService.PreparedDelivery(
                outboxId,
                claim.claimToken(),
                claim.recipientEmail(),
                otp
        );
    }
}
