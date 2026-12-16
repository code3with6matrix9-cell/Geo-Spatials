-- V5: places, aliases, external identifiers, and the single canonical member-geography
-- association used by privacy-safe aggregation.
--
-- Additive and idempotent. No existing table is altered.

CREATE TABLE IF NOT EXISTS geo_places (
    id UUID PRIMARY KEY,
    country_id UUID NOT NULL REFERENCES geo_countries(id),
    state_id UUID REFERENCES geo_states(id),
    name VARCHAR(200) NOT NULL,
    normalized_name VARCHAR(240) NOT NULL,
    feature_code VARCHAR(20),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    source_release_id UUID REFERENCES geo_source_releases(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_geo_places_country_state_name
        UNIQUE (country_id, state_id, normalized_name)
);

CREATE TABLE IF NOT EXISTS geo_place_external_ids (
    id UUID PRIMARY KEY,
    place_id UUID NOT NULL REFERENCES geo_places(id),
    provider VARCHAR(60) NOT NULL,
    external_id VARCHAR(120) NOT NULL,
    source_release_id UUID REFERENCES geo_source_releases(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_geo_place_external_ids_identity
        UNIQUE (provider, external_id, source_release_id)
);

CREATE TABLE IF NOT EXISTS geo_place_aliases (
    id UUID PRIMARY KEY,
    place_id UUID NOT NULL REFERENCES geo_places(id),
    alias VARCHAR(240) NOT NULL,
    normalized_alias VARCHAR(240) NOT NULL,
    language VARCHAR(16),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS member_geography (
    id UUID PRIMARY KEY,
    owner_type VARCHAR(30) NOT NULL,
    owner_id UUID NOT NULL,
    country_id UUID REFERENCES geo_countries(id),
    state_id UUID REFERENCES geo_states(id),
    place_id UUID REFERENCES geo_places(id),
    match_status VARCHAR(20) NOT NULL DEFAULT 'UNMATCHED',
    confidence DOUBLE PRECISION,
    match_source VARCHAR(30) NOT NULL DEFAULT 'REGISTRATION',
    source_release_id UUID REFERENCES geo_source_releases(id),
    reviewed_by VARCHAR(120),
    reviewed_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_member_geography_owner UNIQUE (owner_type, owner_id),
    CONSTRAINT ck_member_geography_owner_type
        CHECK (owner_type IN ('LEARNER', 'EXPERT', 'PARTNER', 'ORGANISATION')),
    CONSTRAINT ck_member_geography_status
        CHECK (match_status IN ('MATCHED', 'AMBIGUOUS', 'UNMATCHED', 'REJECTED')),
    CONSTRAINT ck_member_geography_source
        CHECK (match_source IN ('REGISTRATION', 'ADMINISTRATIVE', 'GEOGRAPHIC_REFERENCE')),
    CONSTRAINT ck_member_geography_confidence
        CHECK (confidence IS NULL OR (confidence >= 0 AND confidence <= 1)),
    CONSTRAINT ck_member_geography_reviewed
        CHECK (
            match_status <> 'REJECTED'
            OR (reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL)
        )
);

CREATE TABLE IF NOT EXISTS geo_match_candidates (
    id UUID PRIMARY KEY,
    owner_type VARCHAR(30) NOT NULL,
    owner_id UUID NOT NULL,
    country_id UUID REFERENCES geo_countries(id),
    state_id UUID REFERENCES geo_states(id),
    place_id UUID REFERENCES geo_places(id),
    confidence DOUBLE PRECISION,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    source_text VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT ck_geo_match_candidates_owner_type
        CHECK (owner_type IN ('LEARNER', 'EXPERT', 'PARTNER', 'ORGANISATION')),
    CONSTRAINT ck_geo_match_candidates_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_geo_match_candidates_confidence
        CHECK (confidence IS NULL OR (confidence >= 0 AND confidence <= 1))
);

CREATE INDEX IF NOT EXISTS idx_geo_places_country ON geo_places (country_id, active);
CREATE INDEX IF NOT EXISTS idx_geo_places_state ON geo_places (state_id, active);
CREATE INDEX IF NOT EXISTS idx_geo_places_normalized ON geo_places (normalized_name);
CREATE INDEX IF NOT EXISTS idx_geo_place_external_ids_place ON geo_place_external_ids (place_id);
CREATE INDEX IF NOT EXISTS idx_geo_place_aliases_place ON geo_place_aliases (place_id);
CREATE INDEX IF NOT EXISTS idx_geo_place_aliases_normalized ON geo_place_aliases (normalized_alias);
CREATE INDEX IF NOT EXISTS idx_member_geography_owner ON member_geography (owner_type, owner_id);
CREATE INDEX IF NOT EXISTS idx_member_geography_country_state
    ON member_geography (country_id, state_id)
    WHERE match_status = 'MATCHED';
CREATE INDEX IF NOT EXISTS idx_geo_match_candidates_owner
    ON geo_match_candidates (owner_type, owner_id, status);
