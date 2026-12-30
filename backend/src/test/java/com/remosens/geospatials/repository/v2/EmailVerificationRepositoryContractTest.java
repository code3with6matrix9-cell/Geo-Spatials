package com.remosens.geospatials.repository.v2;

import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailVerificationRepositoryContractTest {

    @Test
    void verificationAndResendUsePessimisticWriteLocks() throws Exception {
        Method userLock = UserRepository.class.getMethod(
                "findByEmailForUpdate",
                String.class
        );
        Lock userLockAnnotation = userLock.getAnnotation(Lock.class);
        assertNotNull(userLockAnnotation);
        assertEquals(
                LockModeType.PESSIMISTIC_WRITE,
                userLockAnnotation.value()
        );

        Method tokenLock = EmailVerificationTokenRepository.class.getMethod(
                "findActiveByUserIdForUpdate",
                java.util.UUID.class
        );
        Lock tokenLockAnnotation = tokenLock.getAnnotation(Lock.class);
        assertNotNull(tokenLockAnnotation);
        assertEquals(
                LockModeType.PESSIMISTIC_WRITE,
                tokenLockAnnotation.value()
        );
    }

    @Test
    void resendRevocationIsAnExplicitModifyingUpdateQuery() throws Exception {
        Method revoke = EmailVerificationTokenRepository.class.getMethod(
                "revokeAllActiveByUserId",
                java.util.UUID.class,
                java.time.Instant.class
        );
        assertNotNull(revoke.getAnnotation(Modifying.class));
        Query query = revoke.getAnnotation(Query.class);
        assertNotNull(query);
        assertTrue(query.value().contains("revokedAt = :revokedAt"));
        assertTrue(query.value().contains("usedAt is null"));
        assertTrue(query.value().contains("revokedAt is null"));
    }

    @Test
    void v7MigrationIsAdditiveAndCarriesAllRequiredConstraints() throws Exception {
        String migration = readMigration(
                "V7__create_v2_identity_and_email_verification_tables.sql"
        );

        assertTrue(migration.contains("CREATE TABLE users"));
        assertTrue(migration.contains(
                "CREATE TABLE email_verification_tokens"
        ));
        assertFalse(migration.toUpperCase().contains("IF NOT EXISTS"));
        assertTrue(migration.contains("CONSTRAINT uk_users_email UNIQUE (email)"));
        assertTrue(migration.contains(
                "CONSTRAINT uk_email_verification_tokens_token_hash UNIQUE (token_hash)"
        ));
        assertTrue(migration.contains(
                "FOREIGN KEY (user_id) REFERENCES users (id)"
        ));
        assertTrue(migration.contains("expires_at TIMESTAMP WITH TIME ZONE NOT NULL"));
        assertTrue(migration.contains("used_at TIMESTAMP WITH TIME ZONE"));
        assertTrue(migration.contains("revoked_at TIMESTAMP WITH TIME ZONE"));
        assertTrue(migration.contains("attempt_count INTEGER NOT NULL DEFAULT 0"));
        assertTrue(migration.contains("created_at TIMESTAMP WITH TIME ZONE NOT NULL"));
        assertTrue(migration.contains(
                "CREATE UNIQUE INDEX uk_email_verification_tokens_one_active_per_user"
        ));
        assertTrue(migration.contains(
                "WHERE used_at IS NULL AND revoked_at IS NULL"
        ));
        assertTrue(migration.contains(
                "CREATE INDEX idx_email_verification_tokens_user_created"
        ));

        String upper = migration.toUpperCase();
        assertFalse(upper.contains("DROP "));
        assertFalse(upper.contains("DELETE "));
        assertFalse(upper.contains("ALTER "));
    }

    @Test
    void migrationOrderingKeepsV2ThroughV6AndAddsV7AfterV6() throws Exception {
        List<String> names = List.of(
                "V2__create_user_locations.sql",
                "V3__create_phase1_map_consent_domain.sql",
                "V4__create_canonical_geography.sql",
                "V5__create_places_and_member_geography.sql",
                "V6__create_registration_and_gallery_tables.sql",
                "V7__create_v2_identity_and_email_verification_tables.sql"
        );

        for (String name : names) {
            try (InputStream stream = getClass().getResourceAsStream(
                    "/db/migration/" + name
            )) {
                assertNotNull(stream, "Expected migration resource " + name);
            }
        }
        assertEquals(6, names.size());
        assertTrue(names.get(names.size() - 1).startsWith("V7__"));
    }

    private String readMigration(String name) throws Exception {
        try (InputStream stream = getClass().getResourceAsStream(
                "/db/migration/" + name
        )) {
            assertNotNull(stream, "Expected migration resource " + name);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
