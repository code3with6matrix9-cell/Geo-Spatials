-- V9: additive schema for V2 post-registration profile completion and private
-- V2 location capture. Profiles attach only to the V2 users table. Legacy
-- registration and geography tables are intentionally not modified.

CREATE TABLE user_profiles (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,

    profile_completed BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at TIMESTAMP WITH TIME ZONE,

    -- Common profile preferences and descriptive location fields
    consent_to_contact BOOLEAN NOT NULL DEFAULT FALSE,
    notify_on_launch BOOLEAN NOT NULL DEFAULT TRUE,
    country VARCHAR(80),
    state VARCHAR(80),
    city VARCHAR(80),

    -- Private V2 location metadata (WGS84 coordinates when present)
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    location_accuracy_metres DOUBLE PRECISION,
    location_captured_at TIMESTAMP WITH TIME ZONE,
    location_source VARCHAR(20),

    -- LEARNER fields
    current_status VARCHAR(30),
    institution VARCHAR(150),
    field_of_study VARCHAR(150),
    experience_level VARCHAR(20),
    learning_mode VARCHAR(20),
    learning_goal VARCHAR(30),

    -- TRAINER fields
    designation VARCHAR(120),
    organisation VARCHAR(150),
    years_of_experience INTEGER,
    linkedin_url VARCHAR(300),
    portfolio_url VARCHAR(300),
    bio VARCHAR(600),

    -- PARTNER fields
    organisation_name VARCHAR(150),
    organisation_type VARCHAR(30),
    website VARCHAR(300),
    hiring_needs VARCHAR(600),

    -- ACADEMIA fields
    institution_name VARCHAR(150),
    institution_type VARCHAR(30),
    official_website VARCHAR(300),
    representative_designation VARCHAR(40),
    description VARCHAR(600),

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_user_profiles_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT uk_user_profiles_user UNIQUE (user_id),
    CONSTRAINT ck_user_profiles_latitude
        CHECK (latitude IS NULL OR (latitude >= -90 AND latitude <= 90)),
    CONSTRAINT ck_user_profiles_longitude
        CHECK (longitude IS NULL OR (longitude >= -180 AND longitude <= 180)),
    CONSTRAINT ck_user_profiles_coordinate_pair
        CHECK ((latitude IS NULL) = (longitude IS NULL)),
    CONSTRAINT ck_user_profiles_accuracy
        CHECK (location_accuracy_metres IS NULL OR location_accuracy_metres >= 0),
    CONSTRAINT ck_user_profiles_location_source
        CHECK (location_source IS NULL OR location_source IN ('MANUAL', 'BROWSER')),
    CONSTRAINT ck_user_profiles_years_experience
        CHECK (years_of_experience IS NULL
            OR (years_of_experience >= 0 AND years_of_experience <= 60))
);

CREATE INDEX idx_user_profiles_location
    ON user_profiles (country, state, city);

CREATE INDEX idx_user_profiles_coordinates
    ON user_profiles (latitude, longitude)
    WHERE latitude IS NOT NULL AND longitude IS NOT NULL;

CREATE INDEX idx_user_profiles_completed
    ON user_profiles (profile_completed);

CREATE TABLE user_profile_technologies (
    user_profile_id UUID NOT NULL,
    technology VARCHAR(30) NOT NULL,

    CONSTRAINT pk_user_profile_technologies
        PRIMARY KEY (user_profile_id, technology),
    CONSTRAINT fk_user_profile_technologies_profile
        FOREIGN KEY (user_profile_id) REFERENCES user_profiles (id) ON DELETE CASCADE
);

CREATE TABLE user_profile_teaching_formats (
    user_profile_id UUID NOT NULL,
    teaching_format VARCHAR(30) NOT NULL,

    CONSTRAINT pk_user_profile_teaching_formats
        PRIMARY KEY (user_profile_id, teaching_format),
    CONSTRAINT fk_user_profile_teaching_formats_profile
        FOREIGN KEY (user_profile_id) REFERENCES user_profiles (id) ON DELETE CASCADE
);

CREATE TABLE user_profile_sectors (
    user_profile_id UUID NOT NULL,
    sector VARCHAR(30) NOT NULL,

    CONSTRAINT pk_user_profile_sectors
        PRIMARY KEY (user_profile_id, sector),
    CONSTRAINT fk_user_profile_sectors_profile
        FOREIGN KEY (user_profile_id) REFERENCES user_profiles (id) ON DELETE CASCADE
);

CREATE TABLE user_profile_opportunity_types (
    user_profile_id UUID NOT NULL,
    opportunity_type VARCHAR(30) NOT NULL,

    CONSTRAINT pk_user_profile_opportunity_types
        PRIMARY KEY (user_profile_id, opportunity_type),
    CONSTRAINT fk_user_profile_opportunity_types_profile
        FOREIGN KEY (user_profile_id) REFERENCES user_profiles (id) ON DELETE CASCADE
);

CREATE TABLE user_profile_collaboration_interests (
    user_profile_id UUID NOT NULL,
    collaboration_interest VARCHAR(50) NOT NULL,

    CONSTRAINT pk_user_profile_collaboration_interests
        PRIMARY KEY (user_profile_id, collaboration_interest),
    CONSTRAINT fk_user_profile_collaboration_interests_profile
        FOREIGN KEY (user_profile_id) REFERENCES user_profiles (id) ON DELETE CASCADE
);
