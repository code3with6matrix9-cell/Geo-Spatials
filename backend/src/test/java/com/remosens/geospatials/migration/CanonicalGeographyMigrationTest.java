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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Validates the additive V4/V5 canonical geography migrations against a disposable
 * PostgreSQL instance. No local or remote application database is touched.
 */
@Testcontainers(disabledWithoutDocker = true)
class CanonicalGeographyMigrationTest {

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName("geospatials")
                    .withUsername("postgres")
                    .withPassword("postgres");

    @Test
    void latestMigrationsCreateCanonicalGeographyAndKeepAggregationSafe() throws Exception {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();

        try (Connection connection = postgres.createConnection("")) {
            assertTrue(tableExists(connection, "geo_source_releases"));
            assertTrue(tableExists(connection, "geo_countries"));
            assertTrue(tableExists(connection, "geo_states"));
            assertTrue(tableExists(connection, "geo_country_points"));
            assertTrue(tableExists(connection, "geo_state_points"));
            assertTrue(tableExists(connection, "geo_places"));
            assertTrue(tableExists(connection, "geo_place_external_ids"));
            assertTrue(tableExists(connection, "geo_place_aliases"));
            assertTrue(tableExists(connection, "member_geography"));
            assertTrue(tableExists(connection, "geo_match_candidates"));
            // Existing consent schema is preserved.
            assertTrue(columnExists(connection, "map_consents", "aggregate_consent"));

            UUID releaseId = UUID.randomUUID();
            UUID countryId = UUID.randomUUID();
            UUID stateId = UUID.randomUUID();
            UUID ownerId = UUID.randomUUID();

            insertRelease(connection, releaseId);
            insertCountry(connection, countryId, releaseId);
            insertState(connection, stateId, countryId, releaseId);
            insertPoint(connection, "geo_country_points", "country_id", countryId, releaseId);
            insertPoint(connection, "geo_state_points", "state_id", stateId, releaseId);

            insertConsent(connection, ownerId);
            insertMemberGeography(connection, ownerId, countryId, stateId);

            assertEquals(1, eligibleCount(connection));

            // A duplicate owner association is rejected.
            assertThrows(Exception.class,
                    () -> insertMemberGeography(connection, ownerId, countryId, stateId));

            // Revocation removes the member from the aggregate immediately.
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE map_consents SET aggregate_consent = FALSE, "
                            + "aggregate_consent_revoked_at = now() WHERE owner_id = ?")) {
                statement.setObject(1, ownerId);
                statement.executeUpdate();
            }
            assertEquals(0, eligibleCount(connection));

            // An unmatched association is never eligible.
            UUID unmatchedOwner = UUID.randomUUID();
            insertConsent(connection, unmatchedOwner);
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO member_geography "
                            + "(id, owner_type, owner_id, country_id, match_status, match_source, "
                            + "created_at, updated_at) "
                            + "VALUES (?, 'LEARNER', ?, ?, 'UNMATCHED', 'REGISTRATION', now(), now())")) {
                statement.setObject(1, UUID.randomUUID());
                statement.setObject(2, unmatchedOwner);
                statement.setObject(3, countryId);
                statement.executeUpdate();
            }
            assertEquals(0, eligibleCount(connection));

            // Invalid source checksums are rejected by the provenance constraint.
            assertThrows(Exception.class, () -> insertReleaseWithChecksum(connection, "not-a-checksum"));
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

    private boolean columnExists(Connection connection, String table, String column) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT EXISTS (SELECT 1 FROM information_schema.columns "
                        + "WHERE table_name = ? AND column_name = ?)")) {
            statement.setString(1, table);
            statement.setString(2, column);
            ResultSet result = statement.executeQuery();
            return result.next() && result.getBoolean(1);
        }
    }

    private void insertRelease(Connection connection, UUID id) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO geo_source_releases "
                        + "(id, provider, dataset, version, license_id, checksum_sha256, imported_at) "
                        + "VALUES (?, 'geoBoundaries', 'IND-ADM1', 'test', 'CC-BY-4.0', ?, now())")) {
            statement.setObject(1, id);
            statement.setString(2, "a".repeat(64));
            statement.executeUpdate();
        }
    }

    private void insertReleaseWithChecksum(Connection connection, String checksum) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO geo_source_releases "
                        + "(id, provider, dataset, version, checksum_sha256, imported_at) "
                        + "VALUES (?, 'geoBoundaries', 'bad', 'test', ?, now())")) {
            statement.setObject(1, UUID.randomUUID());
            statement.setString(2, checksum);
            statement.executeUpdate();
        }
    }

    private void insertCountry(Connection connection, UUID id, UUID releaseId) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO geo_countries "
                        + "(id, iso_alpha2, iso_alpha3, name, normalized_name, active, "
                        + "source_release_id, created_at, updated_at) "
                        + "VALUES (?, 'IN', 'IND', 'India', 'india', TRUE, ?, now(), now())")) {
            statement.setObject(1, id);
            statement.setObject(2, releaseId);
            statement.executeUpdate();
        }
    }

    private void insertState(Connection connection, UUID id, UUID countryId, UUID releaseId)
            throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO geo_states "
                        + "(id, country_id, code, name, normalized_name, active, "
                        + "source_release_id, created_at, updated_at) "
                        + "VALUES (?, ?, 'UP', 'Uttar Pradesh', 'uttar pradesh', TRUE, ?, now(), now())")) {
            statement.setObject(1, id);
            statement.setObject(2, countryId);
            statement.setObject(3, releaseId);
            statement.executeUpdate();
        }
    }

    private void insertPoint(
            Connection connection,
            String table,
            String ownerColumn,
            UUID ownerId,
            UUID releaseId) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO " + table + " "
                        + "(id, " + ownerColumn + ", latitude, longitude, algorithm, crs, "
                        + "source_checksum, source_release_id, library_version, derived_at, "
                        + "containment_verified) "
                        + "VALUES (?, ?, 26.8, 80.9, 'INTERIOR_POINT', 'EPSG:6933', ?, ?, "
                        + "'jts+proj4j', now(), TRUE)")) {
            statement.setObject(1, UUID.randomUUID());
            statement.setObject(2, ownerId);
            statement.setString(3, "a".repeat(64));
            statement.setObject(4, releaseId);
            statement.executeUpdate();
        }
    }

    private void insertConsent(Connection connection, UUID ownerId) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO map_consents "
                        + "(id, owner_type, owner_id, aggregate_consent, "
                        + "aggregate_consent_granted_at, policy_version, created_at, updated_at) "
                        + "VALUES (?, 'LEARNER', ?, TRUE, now(), 'test-v1', now(), now())")) {
            statement.setObject(1, UUID.randomUUID());
            statement.setObject(2, ownerId);
            statement.executeUpdate();
        }
    }

    private void insertMemberGeography(
            Connection connection,
            UUID ownerId,
            UUID countryId,
            UUID stateId) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO member_geography "
                        + "(id, owner_type, owner_id, country_id, state_id, match_status, "
                        + "confidence, match_source, created_at, updated_at) "
                        + "VALUES (?, 'LEARNER', ?, ?, ?, 'MATCHED', 1.0, 'REGISTRATION', "
                        + "now(), now())")) {
            statement.setObject(1, UUID.randomUUID());
            statement.setObject(2, ownerId);
            statement.setObject(3, countryId);
            statement.setObject(4, stateId);
            statement.executeUpdate();
        }
    }

    private long eligibleCount(Connection connection) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM member_geography mg "
                        + "JOIN map_consents mc "
                        + "ON mc.owner_type = mg.owner_type AND mc.owner_id = mg.owner_id "
                        + "WHERE mc.aggregate_consent = TRUE AND mg.match_status = 'MATCHED'")) {
            ResultSet result = statement.executeQuery();
            assertTrue(result.next());
            return result.getLong(1);
        }
    }
}
