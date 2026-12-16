-- V6: complete the fresh-install schema for the pre-existing registration and gallery
-- tables. These tables were historically created by Hibernate because V1 is absent.
--
-- This migration is additive and idempotent. It never drops, alters or rewrites an
-- existing table. On an existing installation the CREATE TABLE IF NOT EXISTS statements
-- are no-ops; an inventory must still confirm that the existing columns match the
-- entities before switching DDL_AUTO to validate.
--
-- A fresh database now needs only Flyway (baseline at V1, then V2-V6) before Hibernate
-- can validate the complete schema.

CREATE TABLE IF NOT EXISTS learners (
    id UUID PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(254) NOT NULL,
    phone VARCHAR(20),
    city VARCHAR(80) NOT NULL,
    state VARCHAR(80),
    country VARCHAR(80) NOT NULL,
    technologies VARCHAR(255) NOT NULL,
    consent_to_contact BOOLEAN NOT NULL,
    notify_on_launch BOOLEAN NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    current_status VARCHAR(30) NOT NULL,
    institution VARCHAR(150) NOT NULL,
    field_of_study VARCHAR(150),
    experience_level VARCHAR(20) NOT NULL,
    learning_mode VARCHAR(20) NOT NULL,
    learning_goal VARCHAR(30) NOT NULL,

    CONSTRAINT uk_learners_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS experts (
    id UUID PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(254) NOT NULL,
    phone VARCHAR(20),
    city VARCHAR(80) NOT NULL,
    state VARCHAR(80),
    country VARCHAR(80) NOT NULL,
    technologies VARCHAR(255) NOT NULL,
    consent_to_contact BOOLEAN NOT NULL,
    notify_on_launch BOOLEAN NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    designation VARCHAR(120) NOT NULL,
    organisation VARCHAR(150) NOT NULL,
    years_of_experience INTEGER NOT NULL,
    teaching_formats VARCHAR(255) NOT NULL,
    linkedin_url VARCHAR(300),
    portfolio_url VARCHAR(300),
    bio VARCHAR(600),

    CONSTRAINT uk_experts_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS partners (
    id UUID PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(254) NOT NULL,
    phone VARCHAR(20),
    city VARCHAR(80) NOT NULL,
    state VARCHAR(80),
    country VARCHAR(80) NOT NULL,
    technologies VARCHAR(255) NOT NULL,
    consent_to_contact BOOLEAN NOT NULL,
    notify_on_launch BOOLEAN NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    organisation_name VARCHAR(150) NOT NULL,
    organisation_type VARCHAR(30) NOT NULL,
    designation VARCHAR(120) NOT NULL,
    website VARCHAR(300),
    sectors VARCHAR(255) NOT NULL,
    opportunity_types VARCHAR(255) NOT NULL,
    hiring_needs VARCHAR(600),

    CONSTRAINT uk_partners_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS organisations (
    id UUID PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(254) NOT NULL,
    phone VARCHAR(20),
    city VARCHAR(80) NOT NULL,
    state VARCHAR(80),
    country VARCHAR(80) NOT NULL,
    technologies VARCHAR(255) NOT NULL,
    consent_to_contact BOOLEAN NOT NULL,
    notify_on_launch BOOLEAN NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    institution_name VARCHAR(150) NOT NULL,
    institution_type VARCHAR(30) NOT NULL,
    official_website VARCHAR(300),
    designation VARCHAR(40) NOT NULL,
    collaboration_interests VARCHAR(255) NOT NULL,
    description VARCHAR(600),

    CONSTRAINT uk_organisations_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS gallery_files (
    id UUID PRIMARY KEY,
    event_name VARCHAR(120) NOT NULL,
    event_slug VARCHAR(100) NOT NULL,
    original_name VARCHAR(255) NOT NULL,
    relative_path VARCHAR(1000) NOT NULL,
    content_type VARCHAR(150) NOT NULL,
    file_size BIGINT NOT NULL,
    category VARCHAR(20) NOT NULL,
    public_gallery BOOLEAN NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_gallery_files_relative_path UNIQUE (relative_path)
);
