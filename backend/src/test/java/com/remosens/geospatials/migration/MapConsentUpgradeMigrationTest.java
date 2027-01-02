package com.remosens.geospatials.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rehearses the documented V1/V2/V3 state upgrading to the latest additive migrations on
 * a disposable PostgreSQL database. Existing consent/location rows must survive.
 */
@Testcontainers(disabledWithoutDocker = true)
class MapConsentUpgradeMigrationTest {

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName("geospatials")
                    .withUsername("postgres")
                    .withPassword("postgres");

    @Test
    void v3DataSurvivesUpgradeToLatestAndV6CompletesRegistrationSchema() throws Exception {
        var baseConfiguration = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("1");

        baseConfiguration.target("3").load().migrate();

        UUID consentId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID tokenId = UUID.randomUUID();
        UUID locationId = UUID.randomUUID();
        try (Connection connection = postgres.createConnection("")) {
            insertConsent(connection, consentId, ownerId);
            insertToken(connection, tokenId, ownerId);
            insertLocation(connection, locationId, ownerId);
        }

        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("1")
                .load()
                .migrate();

        try (Connection connection = postgres.createConnection("")) {
            assertEquals(1, count(connection, "map_consents"));
            assertEquals(1, count(connection, "consent_link_tokens"));
            assertEquals(1, count(connection, "user_locations"));
            assertFalse(tableExists(connection, "members_geography"));
            assertTrue(tableExists(connection, "member_geography"));
            assertTrue(tableExists(connection, "geo_countries"));
            assertTrue(tableExists(connection, "geo_state_points"));
            assertTrue(tableExists(connection, "learners"));
            assertTrue(tableExists(connection, "experts"));
            assertTrue(tableExists(connection, "partners"));
            assertTrue(tableExists(connection, "organisations"));
            assertTrue(tableExists(connection, "gallery_files"));
            assertTrue(tableExists(connection, "users"));
            assertTrue(tableExists(connection, "email_delivery_outbox"));
            assertTrue(tableExists(connection, "user_profiles"));
            assertEquals(10, latestVersion(connection));
            assertConsentDataPreserved(connection, consentId, ownerId);
            assertTokenDataPreserved(connection, tokenId, ownerId);
            assertLocationDataPreserved(connection, locationId, ownerId);
        }
    }

    private void insertConsent(Connection connection, UUID id, UUID ownerId) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO map_consents "
                        + "(id, owner_type, owner_id, aggregate_consent, created_at, updated_at) "
                        + "VALUES (?, 'LEARNER', ?, FALSE, now(), now())")) {
            statement.setObject(1, id);
            statement.setObject(2, ownerId);
            statement.executeUpdate();
        }
    }

    private void insertToken(Connection connection, UUID id, UUID ownerId) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO consent_link_tokens "
                        + "(id, owner_type, owner_id, action, scope, token_hash, policy_version, "
                        + "expires_at, created_by, created_at) "
                        + "VALUES (?, 'LEARNER', ?, 'GRANT_AGGREGATE', 'AGGREGATE', ?, "
                        + "'2026-05', now() + interval '30 minutes', 'admin', now())")) {
            statement.setObject(1, id);
            statement.setObject(2, ownerId);
            statement.setString(3, "a".repeat(64));
            statement.executeUpdate();
        }
    }

    private void insertLocation(Connection connection, UUID id, UUID ownerId) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO user_locations "
                        + "(id, owner_type, owner_id, country, city, created_at, updated_at) "
                        + "VALUES (?, 'LEARNER', ?, 'India', 'Delhi', now(), now())")) {
            statement.setObject(1, id);
            statement.setObject(2, ownerId);
            statement.executeUpdate();
        }
    }

    private boolean tableExists(Connection connection, String table) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT EXISTS (SELECT 1 FROM information_schema.tables "
                        + "WHERE table_schema = 'public' AND table_name = ?)")) {
            statement.setString(1, table);
            ResultSet result = statement.executeQuery();
            return result.next() && result.getBoolean(1);
        }
    }

    private long count(Connection connection, String table) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM " + table)) {
            ResultSet result = statement.executeQuery();
            assertTrue(result.next());
            return result.getLong(1);
        }
    }

    private int latestVersion(Connection connection) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT MAX(CAST(version AS INTEGER)) FROM flyway_schema_history "
                        + "WHERE success = TRUE AND version IS NOT NULL")) {
            ResultSet result = statement.executeQuery();
            assertTrue(result.next());
            return result.getInt(1);
        }
    }

    private void assertConsentDataPreserved(Connection connection, UUID id, UUID ownerId) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT owner_id, aggregate_consent FROM map_consents WHERE id = ?")) {
            statement.setObject(1, id);
            ResultSet result = statement.executeQuery();
            assertTrue(result.next());
            assertEquals(ownerId, result.getObject("owner_id", UUID.class));
            assertFalse(result.getBoolean("aggregate_consent"));
        }
    }

    private void assertTokenDataPreserved(Connection connection, UUID id, UUID ownerId) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT owner_id, scope, token_hash FROM consent_link_tokens WHERE id = ?")) {
            statement.setObject(1, id);
            ResultSet result = statement.executeQuery();
            assertTrue(result.next());
            assertEquals(ownerId, result.getObject("owner_id", UUID.class));
            assertEquals("AGGREGATE", result.getString("scope"));
            assertEquals("a".repeat(64), result.getString("token_hash"));
        }
    }

    private void assertLocationDataPreserved(Connection connection, UUID id, UUID ownerId) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT owner_id, country, city FROM user_locations WHERE id = ?")) {
            statement.setObject(1, id);
            ResultSet result = statement.executeQuery();
            assertTrue(result.next());
            assertEquals(ownerId, result.getObject("owner_id", UUID.class));
            assertEquals("India", result.getString("country"));
            assertEquals("Delhi", result.getString("city"));
        }
    }
}
