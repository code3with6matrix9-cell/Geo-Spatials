package com.remosens.geospatials.migration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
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
 * Rehearses V2-V10 on disposable PostgreSQL databases. This verifies that a
 * fresh migration succeeds and that pre-existing incompatible tables or
 * indexes fail loudly instead of silently bypassing V7/V8/V9/V10 constraints.
 */
@Testcontainers(disabledWithoutDocker = true)
class V2MigrationPostgresIntegrationTest {

    private static final String SOURCE_DATABASE = "geospatials";

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName(SOURCE_DATABASE)
                    .withUsername("postgres")
                    .withPassword("postgres");

    @Test
    void freshMigrationSucceedsThroughV10WithRequiredConstraintsAndIndexes()
            throws Exception {
        String url = createFreshDatabase("fresh");

        migrate(url, null);

        try (Connection connection = connection(url)) {
            assertEquals(10, latestMigrationVersion(connection));
            assertTrue(tableExists(connection, "users"));
            assertTrue(tableExists(connection, "email_verification_tokens"));
            assertTrue(tableExists(connection, "email_delivery_outbox"));
            assertTrue(tableExists(connection, "user_profiles"));
            assertTrue(tableExists(connection, "user_profile_technologies"));
            assertTrue(indexExists(
                    connection,
                    "uk_email_verification_tokens_one_active_per_user"
            ));
            assertTrue(indexExists(
                    connection,
                    "idx_email_verification_tokens_user_created"
            ));
            assertTrue(indexExists(
                    connection,
                    "uk_email_delivery_outbox_token"
            ));
            assertTrue(indexExists(
                    connection,
                    "idx_email_delivery_outbox_due"
            ));
            assertTrue(indexExists(
                    connection,
                    "idx_email_delivery_outbox_token"
            ));
        }
    }

    @Test
    void preExistingIncompatibleUsersTableFailsInsteadOfBypassingConstraints()
            throws Exception {
        String url = createFreshDatabase("preexisting_table");
        try (Connection connection = connection(url);
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE users (id INTEGER PRIMARY KEY)");
        }

        assertThrows(FlywayException.class, () -> migrate(url, null));

        try (Connection connection = connection(url)) {
            assertFalse(tableExists(connection, "email_verification_tokens"));
        }
    }

    @Test
    void preExistingConflictingIndexFailsInsteadOfBypassingRequiredIndex()
            throws Exception {
        String url = createFreshDatabase("preexisting_index");
        migrate(url, "6");
        try (Connection connection = connection(url);
             Statement statement = connection.createStatement()) {
            statement.execute(
                    "CREATE TABLE unrelated_index_owner "
                            + "(id INTEGER PRIMARY KEY)"
            );
            statement.execute(
                    "CREATE UNIQUE INDEX "
                            + "uk_email_verification_tokens_one_active_per_user "
                            + "ON unrelated_index_owner (id)"
            );
        }

        assertThrows(FlywayException.class, () -> migrate(url, "7"));

        try (Connection connection = connection(url)) {
            assertEquals(6, latestMigrationVersion(connection));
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
        String databaseName = "v2_"
                + suffix
                + "_"
                + UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 12);
        try (Connection connection = connection(
                postgres.getJdbcUrl()
        );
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
