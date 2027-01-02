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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real PostgreSQL coverage for the additive V10 public-map visibility and
 * approximate-location schema. Runs only when Docker/Testcontainers is
 * available.
 */
@Testcontainers(disabledWithoutDocker = true)
class V10PublicMapMigrationPostgresIntegrationTest {

    private static final String SOURCE_DATABASE = "geospatials";

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName(SOURCE_DATABASE)
                    .withUsername("postgres")
                    .withPassword("postgres");

    @Test
    void freshDatabaseMigratesThroughV10WithPublicMapConstraintsAndIndexes()
            throws Exception {
        String url = createFreshDatabase("fresh_v10");
        migrate(url, null);

        try (Connection connection = connection(url)) {
            assertEquals(10, latestMigrationVersion(connection));
            assertTrue(tableExists(connection, "user_profiles"));
            assertTrue(constraintExists(connection, "uk_user_profiles_public_id"));
            assertTrue(constraintExists(connection, "ck_user_profiles_public_latitude"));
            assertTrue(constraintExists(connection, "ck_user_profiles_public_longitude"));
            assertTrue(constraintExists(connection, "ck_user_profiles_public_coordinate_pair"));
            assertTrue(constraintExists(connection, "ck_user_profiles_public_location_level"));
            assertTrue(indexExists(connection, "idx_user_profiles_map_eligible"));
            assertTrue(indexExists(connection, "idx_user_profiles_public_coordinates"));
            assertTrue(indexExists(connection, "idx_users_map_eligibility"));
            assertTrue(indexExists(connection, "idx_user_profile_technologies_technology"));

            UUID firstUser = insertUser(connection, "v10-first@example.com");
            UUID secondUser = insertUser(connection, "v10-second@example.com");
            UUID firstProfile = insertProfile(connection, firstUser);
            UUID secondProfile = insertProfile(connection, secondUser);

            UUID firstPublicId = publicIdFor(connection, firstProfile);
            UUID secondPublicId = publicIdFor(connection, secondProfile);
            assertNotNull(firstPublicId);
            assertNotNull(secondPublicId);
            assertNotEquals(firstPublicId, secondPublicId);
            assertEquals(false, mapVisibleFor(connection, firstProfile));
            assertEquals(null, publicLatitudeFor(connection, firstProfile));
            assertEquals(null, publicLongitudeFor(connection, firstProfile));

            // A valid backend-derived approximation can be stored atomically.
            execute(connection,
                    "UPDATE user_profiles SET map_visible = TRUE, "
                            + "public_latitude = 18.5, public_longitude = 73.8, "
                            + "public_location_level = 'STATE', "
                            + "public_location_resolved_at = now() "
                            + "WHERE id = ?",
                    firstProfile
            );
            assertEquals(true, mapVisibleFor(connection, firstProfile));
            assertEquals(18.5, publicLatitudeFor(connection, firstProfile));

            // Partial unique opaque identifier.
            assertThrows(SQLException.class, () -> execute(connection,
                    "UPDATE user_profiles SET public_id = ? WHERE id = ?",
                    firstPublicId,
                    secondProfile
            ));
            assertThrows(SQLException.class, () -> execute(connection,
                    "UPDATE user_profiles SET public_id = NULL WHERE id = ?",
                    secondProfile
            ));

            // Coordinate range, complete-pair, and location-level constraints.
            assertThrows(SQLException.class, () -> execute(connection,
                    "UPDATE user_profiles SET public_latitude = 90.1, "
                            + "public_longitude = 0 WHERE id = ?",
                    secondProfile
            ));
            assertThrows(SQLException.class, () -> execute(connection,
                    "UPDATE user_profiles SET public_latitude = -90.1, "
                            + "public_longitude = 0 WHERE id = ?",
                    secondProfile
            ));
            assertThrows(SQLException.class, () -> execute(connection,
                    "UPDATE user_profiles SET public_latitude = 0, "
                            + "public_longitude = 180.1 WHERE id = ?",
                    secondProfile
            ));
            assertThrows(SQLException.class, () -> execute(connection,
                    "UPDATE user_profiles SET public_longitude = 0.0 "
                            + "WHERE id = ?",
                    secondProfile
            ));
            assertThrows(SQLException.class, () -> execute(connection,
                    "UPDATE user_profiles SET public_latitude = 0.0 "
                            + "WHERE id = ?",
                    secondProfile
            ));
            assertThrows(SQLException.class, () -> execute(connection,
                    "UPDATE user_profiles SET public_location_level = 'CITY' "
                            + "WHERE id = ?",
                    secondProfile
            ));

            // Disabling visibility is allowed; eligibility queries additionally
            // require valid public coordinates and completed, verified profiles.
            execute(connection,
                    "UPDATE user_profiles SET map_visible = FALSE, "
                            + "public_latitude = NULL, public_longitude = NULL, "
                            + "public_location_level = NULL, "
                            + "public_location_resolved_at = NULL "
                            + "WHERE id = ?",
                    firstProfile
            );
            assertEquals(false, mapVisibleFor(connection, firstProfile));
        }
    }

    @Test
    void upgradeFromV9BackfillsOpaqueIdsAndKeepsProfilesHiddenByDefault()
            throws Exception {
        String url = createFreshDatabase("upgrade_v9_v10");
        migrate(url, "9");

        UUID userId;
        UUID profileId;
        try (Connection connection = connection(url)) {
            assertEquals(9, latestMigrationVersion(connection));
            userId = insertUser(connection, "v10-upgrade@example.com");
            profileId = insertProfile(connection, userId);
        }

        migrate(url, null);

        try (Connection connection = connection(url)) {
            assertEquals(10, latestMigrationVersion(connection));
            assertNotNull(publicIdFor(connection, profileId));
            assertEquals(false, mapVisibleFor(connection, profileId));
            assertEquals(null, publicLatitudeFor(connection, profileId));
            assertEquals(null, publicLongitudeFor(connection, profileId));
            assertEquals(1, count(connection,
                    "SELECT COUNT(*) FROM users WHERE id = '" + userId + "'"));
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
                        + "VALUES (?, 'V10 User', ?, 'hash-value', "
                        + "'+919876543210', 'LEARNER', TRUE, now())",
                id,
                email
        );
        return id;
    }

    private static UUID insertProfile(
            Connection connection,
            UUID userId
    ) throws SQLException {
        UUID id = UUID.randomUUID();
        execute(connection,
                "INSERT INTO user_profiles "
                        + "(id, user_id, profile_completed, consent_to_contact, "
                        + "notify_on_launch, country, state, city, "
                        + "created_at, updated_at) "
                        + "VALUES (?, ?, TRUE, TRUE, TRUE, 'India', 'Maharashtra', "
                        + "'Pune', now(), now())",
                id,
                userId
        );
        return id;
    }

    private static UUID publicIdFor(Connection connection, UUID profileId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT public_id FROM user_profiles WHERE id = ?"
        )) {
            statement.setObject(1, profileId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getObject(1, UUID.class);
            }
        }
    }

    private static boolean mapVisibleFor(Connection connection, UUID profileId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT map_visible FROM user_profiles WHERE id = ?"
        )) {
            statement.setObject(1, profileId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getBoolean(1);
            }
        }
    }

    private static Double publicLatitudeFor(Connection connection, UUID profileId)
            throws SQLException {
        return nullableDouble(
                connection,
                "SELECT public_latitude FROM user_profiles WHERE id = ?",
                profileId
        );
    }

    private static Double publicLongitudeFor(Connection connection, UUID profileId)
            throws SQLException {
        return nullableDouble(
                connection,
                "SELECT public_longitude FROM user_profiles WHERE id = ?",
                profileId
        );
    }

    private static Double nullableDouble(
            Connection connection,
            String sql,
            UUID profileId
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, profileId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                double value = resultSet.getDouble(1);
                return resultSet.wasNull() ? null : value;
            }
        }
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
        String databaseName = "v10_"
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
