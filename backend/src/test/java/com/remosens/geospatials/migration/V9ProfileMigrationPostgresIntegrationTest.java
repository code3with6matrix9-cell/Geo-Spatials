package com.remosens.geospatials.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real PostgreSQL coverage for the additive V9 V2 profile schema. Runs only
 * when Docker/Testcontainers is available.
 */
@Testcontainers(disabledWithoutDocker = true)
class V9ProfileMigrationPostgresIntegrationTest {

    private static final String SOURCE_DATABASE = "geospatials";

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName(SOURCE_DATABASE)
                    .withUsername("postgres")
                    .withPassword("postgres");

    @Test
    void freshDatabaseMigratesThroughV9WithRelationshipsAndLocationChecks()
            throws Exception {
        String url = createFreshDatabase("fresh_v9");
        migrate(url, null);

        try (Connection connection = connection(url)) {
            assertEquals(9, latestMigrationVersion(connection));
            assertTrue(tableExists(connection, "user_profiles"));
            assertTrue(tableExists(connection, "user_profile_technologies"));
            assertTrue(tableExists(connection, "user_profile_teaching_formats"));
            assertTrue(tableExists(connection, "user_profile_sectors"));
            assertTrue(tableExists(connection, "user_profile_opportunity_types"));
            assertTrue(tableExists(connection, "user_profile_collaboration_interests"));
            assertTrue(constraintExists(connection, "fk_user_profiles_user"));
            assertTrue(constraintExists(connection, "uk_user_profiles_user"));
            assertTrue(constraintExists(connection, "ck_user_profiles_latitude"));
            assertTrue(constraintExists(connection, "ck_user_profiles_longitude"));
            assertTrue(constraintExists(connection, "ck_user_profiles_coordinate_pair"));
            assertTrue(constraintExists(connection, "ck_user_profiles_accuracy"));
            assertTrue(constraintExists(connection, "ck_user_profiles_location_source"));
            assertTrue(constraintExists(connection, "ck_user_profiles_years_experience"));
            assertTrue(indexExists(connection, "idx_user_profiles_location"));
            assertTrue(indexExists(connection, "idx_user_profiles_coordinates"));
            assertTrue(indexExists(connection, "idx_user_profiles_completed"));

            // Existing V1-V8 tables remain available alongside the additive V9 schema.
            assertTrue(tableExists(connection, "users"));
            assertTrue(tableExists(connection, "email_verification_tokens"));
            assertTrue(tableExists(connection, "email_delivery_outbox"));
            assertTrue(tableExists(connection, "user_locations"));
            assertTrue(tableExists(connection, "map_consents"));

            UUID userId = insertUser(connection, "fresh-v9@example.com");
            UUID profileId = insertProfile(connection, userId, "MANUAL", null, null);

            // One profile per V2 user.
            assertThrows(SQLException.class, () -> insertProfile(
                    connection,
                    userId,
                    "MANUAL",
                    null,
                    null
            ));

            // Foreign key rejects legacy/orphan identities.
            assertThrows(SQLException.class, () -> insertProfile(
                    connection,
                    UUID.randomUUID(),
                    "MANUAL",
                    null,
                    null
            ));

            // Location and experience constraints.
            assertInsertProfileFails(connection, userId, "GPS", null, null, null);
            assertInsertProfileFails(connection, userId, "MANUAL", 90.1, 0.0, null);
            assertInsertProfileFails(connection, userId, "MANUAL", -90.1, 0.0, null);
            assertInsertProfileFails(connection, userId, "MANUAL", 0.0, 180.1, null);
            assertInsertProfileFails(connection, userId, "MANUAL", 0.0, -180.1, null);
            assertPartialCoordinateFails(connection, userId);
            assertAccuracyCheckFails(connection, userId);
            assertYearsCheckFails(connection, userId, -1);
            assertYearsCheckFails(connection, userId, 61);

            // Multi-select child tables are normalized, unique and cascade with
            // the owning profile.
            execute(connection,
                    "INSERT INTO user_profile_technologies "
                            + "(user_profile_id, technology) VALUES (?, 'GIS')",
                    profileId
            );
            assertThrows(SQLException.class, () -> execute(connection,
                    "INSERT INTO user_profile_technologies "
                            + "(user_profile_id, technology) VALUES (?, 'GIS')",
                    profileId
            ));
            assertThrows(SQLException.class, () -> execute(connection,
                    "INSERT INTO user_profile_technologies "
                            + "(user_profile_id, technology) VALUES (?, 'REMOTE_SENSING')",
                    UUID.randomUUID()
            ));
            execute(connection,
                    "INSERT INTO user_profile_teaching_formats "
                            + "(user_profile_id, teaching_format) VALUES (?, 'COURSE')",
                    profileId
            );
            execute(connection,
                    "INSERT INTO user_profile_sectors "
                            + "(user_profile_id, sector) VALUES (?, 'SMART_CITIES')",
                    profileId
            );
            execute(connection,
                    "INSERT INTO user_profile_opportunity_types "
                            + "(user_profile_id, opportunity_type) VALUES (?, 'JOB')",
                    profileId
            );
            execute(connection,
                    "INSERT INTO user_profile_collaboration_interests "
                            + "(user_profile_id, collaboration_interest) "
                            + "VALUES (?, 'INDUSTRIAL_TRAINING')",
                    profileId
            );

            execute(connection,
                    "DELETE FROM user_profiles WHERE id = ?",
                    profileId
            );
            assertEquals(0, count(connection,
                    "SELECT COUNT(*) FROM user_profile_technologies"));
            assertEquals(0, count(connection,
                    "SELECT COUNT(*) FROM user_profile_teaching_formats"));
        }
    }

    @Test
    void upgradeFromMigratedV8PreservesExistingV2IdentityAndAddsV9()
            throws Exception {
        String url = createFreshDatabase("upgrade_v8_v9");
        migrate(url, "8");
        UUID userId;
        UUID tokenId;
        try (Connection connection = connection(url)) {
            assertEquals(8, latestMigrationVersion(connection));
            assertFalse(tableExists(connection, "user_profiles"));
            userId = insertUser(connection, "upgrade-v8@example.com");
            tokenId = UUID.randomUUID();
            execute(connection,
                    "INSERT INTO email_verification_tokens "
                            + "(id, user_id, token_hash, expires_at, attempt_count, created_at) "
                            + "VALUES (?, ?, ?, now() + interval '10 minutes', 0, now())",
                    tokenId,
                    userId,
                    "a".repeat(64)
            );
        }

        migrate(url, null);

        try (Connection connection = connection(url)) {
            assertEquals(9, latestMigrationVersion(connection));
            assertEquals(1, count(connection,
                    "SELECT COUNT(*) FROM users WHERE id = '" + userId + "'"));
            assertEquals(1, count(connection,
                    "SELECT COUNT(*) FROM email_verification_tokens "
                            + "WHERE id = '" + tokenId + "'"));
            assertTrue(tableExists(connection, "user_profiles"));
            assertEquals(0, count(connection,
                    "SELECT COUNT(*) FROM user_profiles"));

            insertProfile(connection, userId, "MANUAL", null, null);
            assertEquals(1, count(connection,
                    "SELECT COUNT(*) FROM user_profiles WHERE user_id = '"
                            + userId + "'"));
        }
    }

    private static UUID insertUser(
            Connection connection,
            String email
    ) throws SQLException {
        UUID id = UUID.randomUUID();
        execute(connection,
                "INSERT INTO users (id, full_name, email, password_hash, "
                        + "mobile_number, account_type, email_verified, created_at) "
                        + "VALUES (?, 'Integration User', ?, 'hash-value', "
                        + "'+919876543210', 'LEARNER', TRUE, now())",
                id,
                email
        );
        return id;
    }

    private static UUID insertProfile(
            Connection connection,
            UUID userId,
            String source,
            Double latitude,
            Double longitude
    ) throws SQLException {
        UUID id = UUID.randomUUID();
        execute(connection,
                "INSERT INTO user_profiles "
                        + "(id, user_id, profile_completed, consent_to_contact, "
                        + "notify_on_launch, country, city, location_source, "
                        + "latitude, longitude, created_at, updated_at) "
                        + "VALUES (?, ?, TRUE, TRUE, TRUE, 'India', 'Pune', ?, ?, ?, now(), now())",
                id,
                userId,
                source,
                latitude,
                longitude
        );
        return id;
    }

    private static void assertInsertProfileFails(
            Connection connection,
            UUID userId,
            String source,
            Double latitude,
            Double longitude,
            Double accuracy
    ) {
        assertThrows(SQLException.class, () -> execute(connection,
                "INSERT INTO user_profiles "
                        + "(id, user_id, consent_to_contact, notify_on_launch, "
                        + "country, city, location_source, latitude, longitude, "
                        + "location_accuracy_metres, created_at, updated_at) "
                        + "VALUES (?, ?, TRUE, TRUE, 'India', 'Pune', ?, ?, ?, ?, now(), now())",
                UUID.randomUUID(),
                userId,
                source,
                latitude,
                longitude,
                accuracy
        ));
    }

    private static void assertPartialCoordinateFails(
            Connection connection,
            UUID userId
    ) {
        assertThrows(SQLException.class, () -> execute(connection,
                "INSERT INTO user_profiles "
                        + "(id, user_id, consent_to_contact, notify_on_launch, "
                        + "country, city, location_source, latitude, created_at, updated_at) "
                        + "VALUES (?, ?, TRUE, TRUE, 'India', 'Pune', 'BROWSER', 18.5, now(), now())",
                UUID.randomUUID(),
                userId
        ));
    }

    private static void assertAccuracyCheckFails(
            Connection connection,
            UUID userId
    ) {
        assertThrows(SQLException.class, () -> execute(connection,
                "INSERT INTO user_profiles "
                        + "(id, user_id, consent_to_contact, notify_on_launch, "
                        + "country, city, location_source, location_accuracy_metres, "
                        + "created_at, updated_at) "
                        + "VALUES (?, ?, TRUE, TRUE, 'India', 'Pune', 'MANUAL', -0.1, now(), now())",
                UUID.randomUUID(),
                userId
        ));
    }

    private static void assertYearsCheckFails(
            Connection connection,
            UUID userId,
            int years
    ) {
        assertThrows(SQLException.class, () -> execute(connection,
                "INSERT INTO user_profiles "
                        + "(id, user_id, consent_to_contact, notify_on_launch, "
                        + "country, city, location_source, years_of_experience, "
                        + "created_at, updated_at) "
                        + "VALUES (?, ?, TRUE, TRUE, 'India', 'Pune', 'MANUAL', ?, now(), now())",
                UUID.randomUUID(),
                userId,
                years
        ));
    }

    private static void execute(
            Connection connection,
            String sql,
            Object... parameters
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < parameters.length; index++) {
                statement.setObject(index + 1, parameters[index]);
            }
            statement.executeUpdate();
        }
    }

    private static long count(Connection connection, String sql)
            throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            assertTrue(resultSet.next());
            return resultSet.getLong(1);
        }
    }

    private static void migrate(String url, String target) {
        var configuration = Flyway.configure()
                .dataSource(
                        url,
                        postgres.getUsername(),
                        postgres.getPassword()
                )
                .locations("classpath:db/migration");
        if (target != null) {
            configuration.target(target);
        }
        configuration.load().migrate();
    }

    private static String createFreshDatabase(String suffix) throws Exception {
        String databaseName = "v9_"
                + suffix
                + "_"
                + UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 12);
        try (Connection connection = connection(postgres.getJdbcUrl());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + databaseName);
        }
        return postgres.getJdbcUrl().replace(
                "/" + SOURCE_DATABASE,
                "/" + databaseName
        );
    }

    private static Connection connection(String url) throws SQLException {
        return DriverManager.getConnection(
                url,
                postgres.getUsername(),
                postgres.getPassword()
        );
    }

    private static int latestMigrationVersion(Connection connection)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "select coalesce(max(cast(version as integer)), 0) "
                        + "from flyway_schema_history "
                        + "where success = true and version is not null"
        );
             ResultSet resultSet = statement.executeQuery()) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private static boolean tableExists(
            Connection connection,
            String tableName
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "select count(*) from information_schema.tables "
                        + "where table_schema = current_schema() "
                        + "and table_name = ?"
        )) {
            statement.setString(1, tableName);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1) == 1;
            }
        }
    }

    private static boolean constraintExists(
            Connection connection,
            String constraintName
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "select count(*) from pg_constraint where conname = ?"
        )) {
            statement.setString(1, constraintName);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1) == 1;
            }
        }
    }

    private static boolean indexExists(
            Connection connection,
            String indexName
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "select count(*) from pg_indexes "
                        + "where schemaname = current_schema() "
                        + "and indexname = ?"
        )) {
            statement.setString(1, indexName);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1) == 1;
            }
        }
    }
}
