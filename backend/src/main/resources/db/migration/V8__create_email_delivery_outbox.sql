-- V8: durable, transactionally enqueued V2 email delivery outbox.
-- Rows contain no OTP or token hash. The worker generates the OTP, updates the
-- token hash, and sends the email after the registration/resend transaction
-- commits. V2-V7 remain unchanged.

CREATE TABLE email_delivery_outbox (
    id UUID PRIMARY KEY,
    token_id UUID NOT NULL,
    recipient_email VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    attempt_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    next_attempt_at TIMESTAMP WITH TIME ZONE NOT NULL,
    claimed_at TIMESTAMP WITH TIME ZONE,
    claim_token UUID,
    sent_at TIMESTAMP WITH TIME ZONE,
    last_attempt_at TIMESTAMP WITH TIME ZONE,

    CONSTRAINT fk_email_delivery_outbox_token
        FOREIGN KEY (token_id) REFERENCES email_verification_tokens (id),
    CONSTRAINT uk_email_delivery_outbox_token UNIQUE (token_id),
    CONSTRAINT ck_email_delivery_outbox_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'DEAD', 'CANCELLED')),
    CONSTRAINT ck_email_delivery_outbox_attempt_count
        CHECK (attempt_count >= 0),
    CONSTRAINT ck_email_delivery_outbox_recipient
        CHECK (recipient_email = lower(btrim(recipient_email)) AND recipient_email <> ''),
    CONSTRAINT ck_email_delivery_outbox_claim
        CHECK (
            (status = 'PROCESSING' AND claim_token IS NOT NULL AND claimed_at IS NOT NULL)
            OR (status <> 'PROCESSING' AND claim_token IS NULL AND claimed_at IS NULL)
        )
);

CREATE INDEX idx_email_delivery_outbox_due
    ON email_delivery_outbox (status, next_attempt_at);

CREATE INDEX idx_email_delivery_outbox_token
    ON email_delivery_outbox (token_id);
