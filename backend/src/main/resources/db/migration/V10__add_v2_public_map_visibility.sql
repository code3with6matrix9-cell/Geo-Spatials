-- V10: additive public-map visibility and approximate-location fields for V2
-- profiles. Legacy registration, consent and geography tables are untouched.
--
-- map_visible defaults to FALSE so existing profiles stay hidden until the
-- owner explicitly opts in. public_id is a dedicated opaque identifier used by
-- public map endpoints instead of exposing internal profile/user UUIDs.
-- public_latitude/public_longitude are backend-derived representative points
-- from canonical geography tables, never the private captured coordinates.

ALTER TABLE user_profiles
    ADD COLUMN map_visible BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN public_id UUID,
    ADD COLUMN public_latitude DOUBLE PRECISION,
    ADD COLUMN public_longitude DOUBLE PRECISION,
    ADD COLUMN public_location_level VARCHAR(20),
    ADD COLUMN public_location_resolved_at TIMESTAMP WITH TIME ZONE;

-- Backfill a unique opaque identifier for existing V2 profiles, then require it
-- for all future rows. gen_random_uuid() is built into supported PostgreSQL.
UPDATE user_profiles
SET public_id = gen_random_uuid()
WHERE public_id IS NULL;

ALTER TABLE user_profiles
    ALTER COLUMN public_id SET NOT NULL,
    ALTER COLUMN public_id SET DEFAULT gen_random_uuid(),
    ADD CONSTRAINT uk_user_profiles_public_id UNIQUE (public_id),
    ADD CONSTRAINT ck_user_profiles_public_latitude
        CHECK (public_latitude IS NULL OR (public_latitude >= -90 AND public_latitude <= 90)),
    ADD CONSTRAINT ck_user_profiles_public_longitude
        CHECK (public_longitude IS NULL OR (public_longitude >= -180 AND public_longitude <= 180)),
    ADD CONSTRAINT ck_user_profiles_public_coordinate_pair
        CHECK ((public_latitude IS NULL) = (public_longitude IS NULL)),
    ADD CONSTRAINT ck_user_profiles_public_location_level
        CHECK (public_location_level IS NULL
            OR public_location_level IN ('STATE', 'COUNTRY'));

-- Map discovery filters only profiles that explicitly opted in, completed
-- their profile, and have a validated public coordinate pair.
CREATE INDEX idx_user_profiles_map_eligible
    ON user_profiles (country, state, city)
    WHERE map_visible = TRUE
      AND profile_completed = TRUE
      AND public_latitude IS NOT NULL
      AND public_longitude IS NOT NULL;

CREATE INDEX idx_user_profiles_public_coordinates
    ON user_profiles (public_latitude, public_longitude)
    WHERE map_visible = TRUE
      AND profile_completed = TRUE
      AND public_latitude IS NOT NULL
      AND public_longitude IS NOT NULL;

-- Account type lives on the V2 users table; this supports filtering only
-- verified V2 accounts without changing the existing table definition.
CREATE INDEX idx_users_map_eligibility
    ON users (account_type)
    WHERE email_verified = TRUE;

CREATE INDEX idx_user_profile_technologies_technology
    ON user_profile_technologies (technology, user_profile_id);
