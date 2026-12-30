package com.remosens.geospatials.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class MapConsentPostgresMigrationTest {

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName("geospatials")
                    .withUsername("postgres")
                    .withPassword("postgres");

    @Test
    void migrationsCreateDomainWithPrivacySafeConstraints() throws Exception {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .target("3")
                .load()
                .migrate();

        try (Connection connection = postgres.createConnection("")) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO map_consents "
                            + "(id, owner_type, owner_id, aggregate_consent, created_at, updated_at) "
                            + "VALUES (?, 'LEARNER', ?, FALSE, now(), now())")) {
                statement.setObject(1, java.util.UUID.randomUUID());
                statement.setObject(2, java.util.UUID.randomUUID());
                statement.executeUpdate();
            }

            assertThrows(Exception.class, () -> {
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO map_consents "
                                + "(id, owner_type, owner_id, aggregate_consent, "
                                + "aggregate_consent_granted_at, policy_version, created_at, updated_at) "
                                + "VALUES (?, 'LEARNER', ?, TRUE, now(), NULL, now(), now())")) {
                    statement.setObject(1, java.util.UUID.randomUUID());
                    statement.setObject(2, java.util.UUID.randomUUID());
                    statement.executeUpdate();
                }
            });

            java.util.UUID duplicateOwner = java.util.UUID.randomUUID();
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO map_consents "
                            + "(id, owner_type, owner_id, aggregate_consent, created_at, updated_at) "
                            + "VALUES (?, 'EXPERT', ?, FALSE, now(), now())")) {
                statement.setObject(1, java.util.UUID.randomUUID());
                statement.setObject(2, duplicateOwner);
                statement.executeUpdate();
            }

            assertThrows(Exception.class, () -> {
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO map_consents "
                                + "(id, owner_type, owner_id, aggregate_consent, created_at, updated_at) "
                                + "VALUES (?, 'EXPERT', ?, FALSE, now(), now())")) {
                    statement.setObject(1, java.util.UUID.randomUUID());
                    statement.setObject(2, duplicateOwner);
                    statement.executeUpdate();
                }
            });

            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO consent_link_tokens "
                            + "(id, owner_type, owner_id, action, scope, token_hash, policy_version, "
                            + "expires_at, created_by, created_at) "
                            + "VALUES (?, 'LEARNER', ?, 'GRANT_AGGREGATE', 'AGGREGATE', "
                            + "? , 'hybrid-map-aggregate-v1', now() + interval '30 minutes', "
                            + "'admin', now())")) {
                statement.setObject(1, java.util.UUID.randomUUID());
                statement.setObject(2, java.util.UUID.randomUUID());
                statement.setString(3, "a".repeat(64));
                statement.executeUpdate();
            }

            assertThrows(Exception.class, () -> {
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO consent_link_tokens "
                                + "(id, owner_type, owner_id, action, scope, token_hash, policy_version, "
                                + "expires_at, created_by, created_at) "
                                + "VALUES (?, 'LEARNER', ?, 'GRANT_AGGREGATE', 'AGGREGATE', "
                                + "'not-a-sha256-hash', 'hybrid-map-aggregate-v1', "
                                + "now() + interval '30 minutes', 'admin', now())")) {
                    statement.setObject(1, java.util.UUID.randomUUID());
                    statement.setObject(2, java.util.UUID.randomUUID());
                    statement.executeUpdate();
                }
            });

            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT EXISTS "
                            + "(SELECT 1 FROM information_schema.columns "
                            + "WHERE table_name = 'map_consents' AND column_name = 'aggregate_consent')")) {
                ResultSet result = statement.executeQuery();
                assertTrue(result.next());
                assertTrue(result.getBoolean(1));
            }

            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT aggregate_consent FROM map_consents LIMIT 1")) {
                ResultSet result = statement.executeQuery();
                assertTrue(result.next());
                assertFalse(result.getBoolean(1));
            }
        }
    }
}
