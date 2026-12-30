package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.enums.v2.EmailDeliveryStatus;
import com.remosens.geospatials.repository.v2.EmailDeliveryOutboxRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Polls the durable email outbox and delivers OTP messages after the
 * registration/resend transaction commits. Delivery failures are retried with
 * bounded backoff and never expose provider details, recipients, or OTPs.
 */
@Service
public class VerificationOutboxWorker {

    static final Duration STALE_CLAIM_TIMEOUT = Duration.ofMinutes(2);

    private final EmailDeliveryOutboxRepository outboxRepository;
    private final VerificationOutboxTransactionService transactionService;
    private final VerificationEmailDispatcher emailDispatcher;
    private final Clock clock;
    private final int batchSize;
    private final boolean schedulerEnabled;

    public VerificationOutboxWorker(
            EmailDeliveryOutboxRepository outboxRepository,
            VerificationOutboxTransactionService transactionService,
            VerificationEmailDispatcher emailDispatcher,
            @Qualifier("verificationClock") Clock clock,
            @Value("${app.email.v2.outbox.batch-size:20}") int batchSize,
            @Value("${app.email.v2.outbox.scheduler-enabled:true}")
            boolean schedulerEnabled
    ) {
        this.outboxRepository = outboxRepository;
        this.transactionService = transactionService;
        this.emailDispatcher = emailDispatcher;
        this.clock = clock;
        this.batchSize = Math.max(1, batchSize);
        this.schedulerEnabled = schedulerEnabled;
    }

    @Scheduled(fixedDelayString = "${app.email.v2.outbox.poll-interval-ms:5000}")
    public void poll() {
        if (!schedulerEnabled) {
            return;
        }
        processDueMessages();
    }

    public int processDueMessages() {
        if (emailDispatcher.isDeliveryDisabled()) {
            return 0;
        }

        Instant now = clock.instant();
        try {
            transactionService.recoverStaleClaims(
                    now.minus(STALE_CLAIM_TIMEOUT),
                    now
            );
        } catch (RuntimeException exception) {
            return 0;
        }

        List<UUID> dueIds = outboxRepository.findDueIds(
                EmailDeliveryStatus.PENDING,
                now,
                PageRequest.of(0, batchSize)
        );
        int sent = 0;
        for (UUID outboxId : dueIds) {
            VerificationOutboxTransactionService.ClaimedOutbox claim;
            try {
                claim = transactionService.claim(outboxId, clock.instant());
            } catch (RuntimeException exception) {
                continue;
            }
            if (claim == null) {
                continue;
            }

            try {
                VerificationOutboxTransactionService.PreparedDelivery delivery =
                        transactionService.prepare(claim, clock.instant());
                if (delivery == null) {
                    continue;
                }

                try {
                    emailDispatcher.deliverVerificationOtp(
                            delivery.recipientEmail(),
                            delivery.otp()
                    );
                } catch (RuntimeException deliveryFailure) {
                    safelyMarkFailed(claim);
                    continue;
                }

                try {
                    transactionService.markSent(delivery, clock.instant());
                    sent++;
                } catch (RuntimeException persistenceFailure) {
                    // Delivery succeeded; leave the row in PROCESSING so stale
                    // claim recovery can reconcile it without exposing details.
                }
            } catch (RuntimeException exception) {
                safelyMarkFailed(claim);
            }
        }
        return sent;
    }

    private void safelyMarkFailed(
            VerificationOutboxTransactionService.ClaimedOutbox claim
    ) {
        try {
            transactionService.markFailed(claim, clock.instant());
        } catch (RuntimeException ignored) {
            // The stale-claim recovery pass will make the row retryable.
        }
    }
}
