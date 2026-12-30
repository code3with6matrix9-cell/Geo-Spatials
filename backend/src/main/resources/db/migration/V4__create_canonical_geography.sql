-- V4: canonical geography foundation (source releases, countries, states/UTs, points).
--
-- This migration is additive and idempotent so it can run on a fresh database or on a
-- database whose tables were previously created by Hibernate in a development profile.
-- It never touches user_locations, map_consents, consent_link_tokens or location_verifications.

CREATE TABLE IF NOT EXISTS geo_source_releases (
    id UUID PRIMARY KEY,
    provider VARCHAR(60) NOT NULL,
    dataset VARCHAR(80) NOT NULL,
    version VARCHAR(80) NOT NULL,
    release_date DATE,
    license_id VARCHAR(80),
    license_url VARCHAR(300),
    attribution VARCHAR(800),
    artifact_url VARCHAR(600),
    checksum_sha256 VARCHAR(64) NOT NULL,
    imported_at TIMESTAMP WITH TIME ZONE NOT NULL,
    notes VARCHAR(1000),

    CONSTRAINT uk_geo_source_release_identity
        UNIQUE (provider, dataset, version, checksum_sha256),
    CONSTRAINT ck_geo_source_release_checksum
        CHECK (checksum_sha256 ~ '^[0-9a-f]{64}$')
);

CREATE TABLE IF NOT EXISTS geo_countries (
    id UUID PRIMARY KEY,
    iso_alpha2 VARCHAR(2) NOT NULL,
    iso_alpha3 VARCHAR(3),
    numeric_code VARCHAR(3),
    name VARCHAR(120) NOT NULL,
    normalized_name VARCHAR(160) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    source_release_id UUID REFERENCES geo_source_releases(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_geo_countries_iso_alpha2 UNIQUE (iso_alpha2),
    CONSTRAINT uk_geo_countries_normalized_name UNIQUE (normalized_name),
    CONSTRAINT ck_geo_countries_iso_alpha2 CHECK (iso_alpha2 ~ '^[A-Z]{2}$')
);

CREATE TABLE IF NOT EXISTS geo_states (
    id UUID PRIMARY KEY,
    country_id UUID NOT NULL REFERENCES geo_countries(id),
    code VARCHAR(24) NOT NULL,
    name VARCHAR(160) NOT NULL,
    normalized_name VARCHAR(200) NOT NULL,
    boundary_external_id VARCHAR(160),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    source_release_id UUID REFERENCES geo_source_releases(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_geo_states_country_code UNIQUE (country_id, code),
    CONSTRAINT uk_geo_states_country_name UNIQUE (country_id, normalized_name)
);

CREATE TABLE IF NOT EXISTS geo_country_points (
    id UUID PRIMARY KEY,
    country_id UUID NOT NULL REFERENCES geo_countries(id),
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    algorithm VARCHAR(80) NOT NULL,
    crs VARCHAR(120) NOT NULL,
    source_checksum VARCHAR(64),
    source_release_id UUID REFERENCES geo_source_releases(id),
    library_version VARCHAR(80),
    derived_at TIMESTAMP WITH TIME ZONE NOT NULL,
    containment_verified BOOLEAN NOT NULL DEFAULT FALSE,

    CONSTRAINT uk_geo_country_points_country UNIQUE (country_id),
    CONSTRAINT ck_geo_country_points_latitude CHECK (latitude >= -90 AND latitude <= 90),
    CONSTRAINT ck_geo_country_points_longitude CHECK (longitude >= -180 AND longitude <= 180)
);

CREATE TABLE IF NOT EXISTS geo_state_points (
    id UUID PRIMARY KEY,
    state_id UUID NOT NULL REFERENCES geo_states(id),
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    algorithm VARCHAR(80) NOT NULL,
    crs VARCHAR(120) NOT NULL,
    source_checksum VARCHAR(64),
    source_release_id UUID REFERENCES geo_source_releases(id),
    library_version VARCHAR(80),
    derived_at TIMESTAMP WITH TIME ZONE NOT NULL,
    containment_verified BOOLEAN NOT NULL DEFAULT FALSE,

    CONSTRAINT uk_geo_state_points_state UNIQUE (state_id),
    CONSTRAINT ck_geo_state_points_latitude CHECK (latitude >= -90 AND latitude <= 90),
    CONSTRAINT ck_geo_state_points_longitude CHECK (longitude >= -180 AND longitude <= 180)
);

CREATE INDEX IF NOT EXISTS idx_geo_countries_active ON geo_countries (active, name);
CREATE INDEX IF NOT EXISTS idx_geo_states_country ON geo_states (country_id, active, name);
CREATE INDEX IF NOT EXISTS idx_geo_states_code ON geo_states (code);
CREATE INDEX IF NOT EXISTS idx_geo_state_points_state ON geo_state_points (state_id);
CREATE INDEX IF NOT EXISTS idx_geo_source_releases_provider ON geo_source_releases (provider, dataset);
