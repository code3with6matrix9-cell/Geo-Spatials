CREATE TABLE IF NOT EXISTS user_locations (
    id UUID PRIMARY KEY,
    owner_type VARCHAR(30) NOT NULL,
    owner_id UUID NOT NULL,
    country VARCHAR(80) NOT NULL,
    state VARCHAR(80),
    city VARCHAR(80) NOT NULL,
    address_line VARCHAR(300),
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    public_latitude DOUBLE PRECISION,
    public_longitude DOUBLE PRECISION,
    location_type VARCHAR(30) NOT NULL DEFAULT 'CITY',
    visibility VARCHAR(30) NOT NULL DEFAULT 'PRIVATE',
    source VARCHAR(30) NOT NULL DEFAULT 'REGISTRATION',
    visibility_consent BOOLEAN NOT NULL DEFAULT FALSE,
    visibility_consent_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uk_user_locations_owner UNIQUE (owner_type, owner_id),
    CONSTRAINT ck_user_locations_owner_type
        CHECK (owner_type IN ('LEARNER', 'EXPERT', 'PARTNER', 'ORGANISATION')),
    CONSTRAINT ck_user_locations_location_type
        CHECK (location_type IN ('RESIDENTIAL', 'CITY', 'OFFICE', 'ORGANIZATION')),
    CONSTRAINT ck_user_locations_visibility
        CHECK (visibility IN ('PRIVATE', 'APPROXIMATE', 'PUBLIC')),
    CONSTRAINT ck_user_locations_source
        CHECK (source IN ('REGISTRATION', 'ADMINISTRATIVE', 'GEOCODING', 'MANUAL')),
    CONSTRAINT ck_user_locations_private_latitude
        CHECK (latitude IS NULL OR (latitude >= -90 AND latitude <= 90)),
    CONSTRAINT ck_user_locations_private_longitude
        CHECK (longitude IS NULL OR (longitude >= -180 AND longitude <= 180)),
    CONSTRAINT ck_user_locations_public_latitude
        CHECK (public_latitude IS NULL OR (public_latitude >= -90 AND public_latitude <= 90)),
    CONSTRAINT ck_user_locations_public_longitude
        CHECK (public_longitude IS NULL OR (public_longitude >= -180 AND public_longitude <= 180)),
    CONSTRAINT ck_user_locations_coordinate_pairs
        CHECK (
            (latitude IS NULL AND longitude IS NULL)
            OR (latitude IS NOT NULL AND longitude IS NOT NULL)
        ),
    CONSTRAINT ck_user_locations_public_coordinate_pairs
        CHECK (
            (public_latitude IS NULL AND public_longitude IS NULL)
            OR (public_latitude IS NOT NULL AND public_longitude IS NOT NULL)
        ),
    CONSTRAINT ck_user_locations_public_private_coordinates_separate
        CHECK (
            latitude IS NULL
            OR longitude IS NULL
            OR public_latitude IS NULL
            OR public_longitude IS NULL
            OR public_latitude <> latitude
            OR public_longitude <> longitude
        ),
    CONSTRAINT ck_user_locations_visible_consent
        CHECK (
            visibility = 'PRIVATE'
            OR (visibility_consent = TRUE AND visibility_consent_at IS NOT NULL)
        ),
    CONSTRAINT ck_user_locations_visible_public_coordinates
        CHECK (
            visibility = 'PRIVATE'
            OR (public_latitude IS NOT NULL AND public_longitude IS NOT NULL)
        ),
    CONSTRAINT ck_user_locations_public_professional_location
        CHECK (
            visibility <> 'PUBLIC'
            OR (
                location_type IN ('OFFICE', 'ORGANIZATION')
                AND owner_type IN ('PARTNER', 'ORGANISATION')
            )
        )
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'uk_user_locations_owner'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT uk_user_locations_owner UNIQUE (owner_type, owner_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_owner_type'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_owner_type
            CHECK (owner_type IN ('LEARNER', 'EXPERT', 'PARTNER', 'ORGANISATION'));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_location_type'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_location_type
            CHECK (location_type IN ('RESIDENTIAL', 'CITY', 'OFFICE', 'ORGANIZATION'));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_visibility'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_visibility
            CHECK (visibility IN ('PRIVATE', 'APPROXIMATE', 'PUBLIC'));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_source'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_source
            CHECK (source IN ('REGISTRATION', 'ADMINISTRATIVE', 'GEOCODING', 'MANUAL'));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_private_latitude'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_private_latitude
            CHECK (latitude IS NULL OR (latitude >= -90 AND latitude <= 90));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_private_longitude'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_private_longitude
            CHECK (longitude IS NULL OR (longitude >= -180 AND longitude <= 180));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_public_latitude'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_public_latitude
            CHECK (public_latitude IS NULL OR (public_latitude >= -90 AND public_latitude <= 90));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_public_longitude'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_public_longitude
            CHECK (public_longitude IS NULL OR (public_longitude >= -180 AND public_longitude <= 180));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_coordinate_pairs'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_coordinate_pairs
            CHECK (
                (latitude IS NULL AND longitude IS NULL)
                OR (latitude IS NOT NULL AND longitude IS NOT NULL)
            );
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_public_coordinate_pairs'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_public_coordinate_pairs
            CHECK (
                (public_latitude IS NULL AND public_longitude IS NULL)
                OR (public_latitude IS NOT NULL AND public_longitude IS NOT NULL)
            );
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_public_private_coordinates_separate'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_public_private_coordinates_separate
            CHECK (
                latitude IS NULL
                OR longitude IS NULL
                OR public_latitude IS NULL
                OR public_longitude IS NULL
                OR public_latitude <> latitude
                OR public_longitude <> longitude
            );
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_visible_consent'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_visible_consent
            CHECK (
                visibility = 'PRIVATE'
                OR (visibility_consent = TRUE AND visibility_consent_at IS NOT NULL)
            );
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_visible_public_coordinates'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_visible_public_coordinates
            CHECK (
                visibility = 'PRIVATE'
                OR (public_latitude IS NOT NULL AND public_longitude IS NOT NULL)
            );
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_user_locations_public_professional_location'
          AND conrelid = 'public.user_locations'::regclass
    ) THEN
        ALTER TABLE user_locations
            ADD CONSTRAINT ck_user_locations_public_professional_location
            CHECK (
                visibility <> 'PUBLIC'
                OR (
                    location_type IN ('OFFICE', 'ORGANIZATION')
                    AND owner_type IN ('PARTNER', 'ORGANISATION')
                )
            );
    END IF;
END
$$;

CREATE INDEX IF NOT EXISTS idx_user_locations_owner_type
    ON user_locations (owner_type);

CREATE INDEX IF NOT EXISTS idx_user_locations_owner
    ON user_locations (owner_type, owner_id);

CREATE INDEX IF NOT EXISTS idx_user_locations_visibility
    ON user_locations (visibility);

CREATE INDEX IF NOT EXISTS idx_user_locations_city
    ON user_locations (lower(city));

CREATE INDEX IF NOT EXISTS idx_user_locations_state
    ON user_locations (lower(state));

CREATE INDEX IF NOT EXISTS idx_user_locations_public_coordinates
    ON user_locations (public_latitude, public_longitude)
    WHERE visibility IN ('APPROXIMATE', 'PUBLIC')
      AND visibility_consent = TRUE;
