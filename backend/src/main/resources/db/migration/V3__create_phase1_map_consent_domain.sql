CREATE TABLE map_consents (
    id UUID PRIMARY KEY,
    owner_type VARCHAR(30) NOT NULL,
    owner_id UUID NOT NULL,
    aggregate_consent BOOLEAN NOT NULL DEFAULT FALSE,
    aggregate_consent_granted_at TIMESTAMP WITH TIME ZONE,
    aggregate_consent_revoked_at TIMESTAMP WITH TIME ZONE,
    policy_version VARCHAR(80),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_map_consents_owner UNIQUE (owner_type, owner_id),
    CONSTRAINT ck_map_consents_owner_type
        CHECK (owner_type IN ('LEARNER', 'EXPERT', 'PARTNER', 'ORGANISATION')),
    CONSTRAINT ck_map_consents_active_state
        CHECK (
            aggregate_consent = FALSE
            OR (
                aggregate_consent = TRUE
                AND aggregate_consent_granted_at IS NOT NULL
                AND aggregate_consent_revoked_at IS NULL
                AND policy_version IS NOT NULL
            )
        ),
    CONSTRAINT ck_map_consents_revoke_state
        CHECK (
            aggregate_consent_granted_at IS NULL
            OR aggregate_consent_revoked_at IS NOT NULL
            OR aggregate_consent = TRUE
        )
);

CREATE INDEX idx_map_consents_owner_type ON map_consents(owner_type);
CREATE INDEX idx_map_consents_owner ON map_consents(owner_type, owner_id);
CREATE INDEX idx_map_consents_aggregate ON map_consents(aggregate_consent);

CREATE TABLE map_consent_audit (
    id UUID PRIMARY KEY,
    owner_type VARCHAR(30) NOT NULL,
    owner_id UUID NOT NULL,
    action VARCHAR(20) NOT NULL,
    actor_type VARCHAR(30) NOT NULL,
    actor_identifier VARCHAR(120),
    scope VARCHAR(30) NOT NULL DEFAULT 'AGGREGATE',
    previous_value BOOLEAN NOT NULL,
    new_value BOOLEAN NOT NULL,
    policy_version VARCHAR(80),
    correlation_id UUID,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT ck_map_consent_audit_owner_type
        CHECK (owner_type IN ('LEARNER', 'EXPERT', 'PARTNER', 'ORGANISATION')),
    CONSTRAINT ck_map_consent_audit_action
        CHECK (action IN ('GRANT', 'REVOKE', 'REJECT', 'EXPIRE')),
    CONSTRAINT ck_map_consent_audit_actor
        CHECK (actor_type IN ('ADMIN', 'SIGNED_LINK_MEMBER', 'SYSTEM')),
    CONSTRAINT ck_map_consent_audit_scope
        CHECK (scope = 'AGGREGATE')
);

CREATE INDEX idx_map_consent_audit_owner
    ON map_consent_audit(owner_type, owner_id, created_at DESC);

CREATE TABLE consent_link_tokens (
    id UUID PRIMARY KEY,
    owner_type VARCHAR(30) NOT NULL,
    owner_id UUID NOT NULL,
    action VARCHAR(30) NOT NULL,
    scope VARCHAR(30) NOT NULL DEFAULT 'AGGREGATE',
    token_hash VARCHAR(64) NOT NULL,
    policy_version VARCHAR(80) NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at TIMESTAMP WITH TIME ZONE,
    revoked_at TIMESTAMP WITH TIME ZONE,
    created_by VARCHAR(120) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_consent_link_token_hash UNIQUE (token_hash),
    CONSTRAINT ck_consent_link_tokens_owner_type
        CHECK (owner_type IN ('LEARNER', 'EXPERT', 'PARTNER', 'ORGANISATION')),
    CONSTRAINT ck_consent_link_tokens_action
        CHECK (action IN ('GRANT_AGGREGATE', 'REVOKE_AGGREGATE')),
    CONSTRAINT ck_consent_link_tokens_scope
        CHECK (scope = 'AGGREGATE'),
    CONSTRAINT ck_consent_link_tokens_hash
        CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_consent_link_tokens_usage
        CHECK (used_at IS NULL OR revoked_at IS NULL)
);

CREATE INDEX idx_consent_link_tokens_owner
    ON consent_link_tokens(owner_type, owner_id);
CREATE INDEX idx_consent_link_tokens_expiry
    ON consent_link_tokens(expires_at);

CREATE TABLE location_verifications (
    id UUID PRIMARY KEY,
    owner_type VARCHAR(30) NOT NULL,
    owner_id UUID NOT NULL,
    canonical_country_id VARCHAR(20),
    canonical_state_id VARCHAR(30),
    canonical_city_id VARCHAR(50),
    exact_location_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    admin_verified BOOLEAN NOT NULL DEFAULT FALSE,
    admin_verified_at TIMESTAMP WITH TIME ZONE,
    verified_by VARCHAR(120),
    verification_source VARCHAR(30),
    rejection_reason VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_location_verifications_owner UNIQUE (owner_type, owner_id),
    CONSTRAINT ck_location_verifications_owner_type
        CHECK (owner_type IN ('LEARNER', 'EXPERT', 'PARTNER', 'ORGANISATION')),
    CONSTRAINT ck_location_verifications_status
        CHECK (exact_location_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_location_verifications_source
        CHECK (
            verification_source IS NULL
            OR verification_source IN ('ADMINISTRATIVE', 'REGISTRATION', 'GEOGRAPHIC_REFERENCE')
        ),
    CONSTRAINT ck_location_verifications_approved
        CHECK (
            admin_verified = FALSE
            OR (
                exact_location_status = 'APPROVED'
                AND admin_verified_at IS NOT NULL
                AND verified_by IS NOT NULL
                AND canonical_country_id IS NOT NULL
            )
        ),
    CONSTRAINT ck_location_verifications_rejected
        CHECK (
            exact_location_status <> 'REJECTED'
            OR (
                rejection_reason IS NOT NULL
                AND btrim(rejection_reason) <> ''
            )
        )
);

CREATE INDEX idx_location_verifications_owner_type
    ON location_verifications(owner_type);
