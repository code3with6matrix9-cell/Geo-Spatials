package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.entity.v2.EmailDeliveryOutbox;
import com.remosens.geospatials.entity.v2.EmailVerificationToken;
import com.remosens.geospatials.enums.v2.EmailDeliveryStatus;
import com.remosens.geospatials.repository.v2.EmailDeliveryOutboxRepository;
import com.remosens.geospatials.repository.v2.EmailVerificationTokenRepository;
import com.remosens.geospatials.security.v2.OtpGenerator;
import com.remosens.geospatials.security.v2.OtpHashService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Short transactional steps for the durable email outbox. SMTP I/O never runs
 * inside these transactions; the worker claims a row, prepares the OTP/token
 * hash, sends outside the transaction, and records the outcome separately.
 */
@Service
public class VerificationOutboxTransactionService {

    static final int MAX_ATTEMPTS = 5;
    private static final Duration INITIAL_BACKOFF = Duration.ofSeconds(30);
    private static final Duration MAX_BACKOFF = Duration.ofMinutes(5);

    private static final EmailDeliveryStatus PENDING = EmailDeliveryStatus.PENDING;
    private static final EmailDeliveryStatus PROCESSING = EmailDeliveryStatus.PROCESSING;
    private static final EmailDeliveryStatus SENT = EmailDeliveryStatus.SENT;
    private static final EmailDeliveryStatus DEAD = EmailDeliveryStatus.DEAD;
    private static final EmailDeliveryStatus CANCELLED = EmailDeliveryStatus.CANCELLED;

    private final EmailDeliveryOutboxRepository outboxRepository;
    private final EmailVerificationTokenRepository tokenRepository;
    private final OtpGenerator otpGenerator;
    private final OtpHashService otpHashService;

    public VerificationOutboxTransactionService(
            EmailDeliveryOutboxRepository outboxRepository,
            EmailVerificationTokenRepository tokenRepository,
            OtpGenerator otpGenerator,
            OtpHashService otpHashService
    ) {
        this.outboxRepository = outboxRepository;
        this.tokenRepository = tokenRepository;
        this.otpGenerator = otpGenerator;
        this.otpHashService = otpHashService;
    }

    @Transactional
    public int recoverStaleClaims(Instant staleBefore, Instant now) {
        return outboxRepository.recoverStaleClaims(
                PROCESSING,
                PENDING,
                staleBefore,
                now
        );
    }

    @Transactional
    public ClaimedOutbox claim(UUID outboxId, Instant now) {
        UUID claimToken = UUID.randomUUID();
        int updated = outboxRepository.claim(
                outboxId,
                PENDING,
                PROCESSING,
                claimToken,
                now
        );
        if (updated != 1) {
            return null;
        }

        Optional<EmailDeliveryOutbox> claimed =
                outboxRepository.findById(outboxId);
        if (claimed.isEmpty()
                || claimed.get().getStatus() != PROCESSING
                || !claimToken.equals(claimed.get().getClaimToken())) {
            return null;
        }

        EmailDeliveryOutbox row = claimed.get();
        return new ClaimedOutbox(
                row.getId(),
                row.getToken().getId(),
                row.getRecipientEmail(),
                claimToken,
                row.getAttemptCount()
        );
    }

    @Transactional
    public PreparedDelivery prepare(ClaimedOutbox claim, Instant now) {
        Optional<EmailDeliveryOutbox> rowResult =
                outboxRepository.findById(claim.outboxId());
        if (rowResult.isEmpty()) {
            return null;
        }

        EmailDeliveryOutbox row = rowResult.get();
        if (row.getStatus() != PROCESSING
                || !claim.claimToken().equals(row.getClaimToken())) {
            return null;
        }

        Optional<EmailVerificationToken> tokenResult =
                tokenRepository.findByIdForUpdate(claim.tokenId());
        if (tokenResult.isEmpty()) {
            outboxRepository.releaseClaim(
                    claim.outboxId(),
                    PROCESSING,
                    claim.claimToken(),
                    CANCELLED,
                    now
            );
            return null;
        }

        EmailVerificationToken token = tokenResult.get();
        if (token.getUsedAt() != null || token.getRevokedAt() != null) {
            outboxRepository.releaseClaim(
                    claim.outboxId(),
                    PROCESSING,
                    claim.claimToken(),
                    CANCELLED,
                    now
            );
            return null;
        }

        if (!token.getExpiresAt().isAfter(now)) {
            token.setRevokedAt(now);
            tokenRepository.save(token);
            outboxRepository.releaseClaim(
                    claim.outboxId(),
                    PROCESSING,
                    claim.claimToken(),
                    CANCELLED,
                    now
            );
            return null;
        }

        String otp = otpGenerator.generate();
        token.setTokenHash(otpHashService.hash(
                row.getRecipientEmail(),
                otp,
                token.getId()
        ));
        tokenRepository.saveAndFlush(token);

        return new PreparedDelivery(
                claim.outboxId(),
                claim.claimToken(),
                row.getRecipientEmail(),
                otp
        );
    }

    @Transactional
    public void markSent(PreparedDelivery delivery, Instant now) {
        outboxRepository.markSent(
                delivery.outboxId(),
                PROCESSING,
                delivery.claimToken(),
                SENT,
                now
        );
    }

    @Transactional
    public void markFailed(ClaimedOutbox claim, Instant now) {
        boolean exhausted = claim.attemptCount() >= MAX_ATTEMPTS;
        EmailDeliveryStatus nextStatus = exhausted ? DEAD : PENDING;
        Instant nextAttemptAt = exhausted
                ? now
                : now.plus(backoffFor(claim.attemptCount()));

        int updated = outboxRepository.releaseClaim(
                claim.outboxId(),
                PROCESSING,
                claim.claimToken(),
                nextStatus,
                nextAttemptAt
        );
        if (updated == 1 && exhausted) {
            tokenRepository.revokeIfActive(claim.tokenId(), now);
        }
    }

    static Duration backoffFor(int attemptCount) {
        int exponent = Math.max(0, attemptCount - 1);
        long seconds = INITIAL_BACKOFF.toSeconds() << Math.min(exponent, 10);
        return Duration.ofSeconds(Math.min(
                MAX_BACKOFF.toSeconds(),
                seconds
        ));
    }

    public record ClaimedOutbox(
            UUID outboxId,
            UUID tokenId,
            String recipientEmail,
            UUID claimToken,
            int attemptCount
    ) {
        @Override
        public String toString() {
            return "ClaimedOutbox[outboxId=" + outboxId
                    + ", tokenId=" + tokenId
                    + ", recipientEmail=<redacted>"
                    + ", attemptCount=" + attemptCount + "]";
        }
    }

    public record PreparedDelivery(
            UUID outboxId,
            UUID claimToken,
            String recipientEmail,
            String otp
    ) {
        @Override
        public String toString() {
            return "PreparedDelivery[outboxId=" + outboxId
                    + ", recipientEmail=<redacted>, otp=<redacted>]";
        }
    }
}
