-- V7: additive schema for the independent V2 user identity and email
-- verification lifecycle. This migration does not modify any existing table
-- or any legacy/pre-existing V2 domain data.

-- Deliberately fail on pre-existing tables or indexes with these names: an
-- incompatible object must not silently bypass the required constraints.
CREATE TABLE users (
    id UUID PRIMARY KEY,
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    mobile_number VARCHAR(20) NOT NULL,
    account_type VARCHAR(30) NOT NULL,
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_account_type
        CHECK (account_type IN ('LEARNER', 'TRAINER', 'PARTNER', 'ACADEMIA')),
    CONSTRAINT ck_users_normalized_email
        CHECK (email = lower(btrim(email)) AND email <> '')
);

CREATE TABLE email_verification_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at TIMESTAMP WITH TIME ZONE,
    revoked_at TIMESTAMP WITH TIME ZONE,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_email_verification_tokens_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT uk_email_verification_tokens_token_hash UNIQUE (token_hash),
    CONSTRAINT ck_email_verification_tokens_attempt_count
        CHECK (attempt_count >= 0 AND attempt_count <= 5)
);

-- PostgreSQL partial unique index enforcing at most one active token per user.
-- Used and revoked tokens remain in the table as historical records.
CREATE UNIQUE INDEX uk_email_verification_tokens_one_active_per_user
    ON email_verification_tokens (user_id)
    WHERE used_at IS NULL AND revoked_at IS NULL;

CREATE INDEX idx_email_verification_tokens_user_created
    ON email_verification_tokens (user_id, created_at);
