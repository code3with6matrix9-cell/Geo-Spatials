package com.remosens.geospatials.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeploymentConfigurationValidatorTest {

    @Test
    void defaultConfigurationWithoutCredentialsFailsClosed() {
        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> DeploymentConfigurationValidator.validate(
                        new MockEnvironment()
                )
        );

        assertTrue(exception.getMessage().contains("DB_URL"));
    }

    @Test
    void completeProductionConfigurationPassesWhenSecureCookieIsNotDisabled() {
        MockEnvironment environment = validProductionEnvironment();

        assertDoesNotThrow(
                () -> DeploymentConfigurationValidator.validate(environment)
        );
    }

    @Test
    void localPostgresDefaultsWorkWithoutActivatingDevProfile() {
        MockEnvironment environment = validLocalEnvironment();

        assertDoesNotThrow(
                () -> DeploymentConfigurationValidator.validate(environment)
        );
    }

    @Test
    void explicitDevProfileAllowsLocalOnlyFallbacks() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("dev");

        assertDoesNotThrow(
                () -> DeploymentConfigurationValidator.validate(environment)
        );
    }

    @Test
    void incompleteProductionCredentialsFailClosed() {
        assertMissing(
                validProductionEnvironment().withProperty(
                        "spring.datasource.url", " "
                ),
                "DB_URL"
        );
        assertMissing(
                validProductionEnvironment().withProperty(
                        "spring.datasource.username", ""
                ),
                "DB_USERNAME"
        );
        assertMissing(
                validProductionEnvironment().withProperty(
                        "spring.datasource.password", "  "
                ),
                "DB_PASSWORD"
        );
        assertMissing(
                validProductionEnvironment().withProperty(
                        "app.security.admin.username", ""
                ),
                "ADMIN_USERNAME"
        );
        assertMissing(
                validProductionEnvironment().withProperty(
                        "app.security.admin.password", ""
                ),
                "ADMIN_PASSWORD"
        );
    }

    @Test
    void localDatabaseStillRequiresUrlAndCredentials() {
        assertMissing(
                validLocalEnvironment().withProperty(
                        "spring.datasource.url", ""
                ),
                "DB_URL"
        );
        assertMissing(
                validLocalEnvironment().withProperty(
                        "spring.datasource.username", " "
                ),
                "DB_USERNAME"
        );
        assertMissing(
                validLocalEnvironment().withProperty(
                        "spring.datasource.password", ""
                ),
                "DB_PASSWORD"
        );
    }

    @Test
    void nonPostgresDatabaseUrlIsRejected() {
        MockEnvironment environment = validProductionEnvironment()
                .withProperty("spring.datasource.url", "jdbc:h2:mem:test");

        assertThrows(
                IllegalStateException.class,
                () -> DeploymentConfigurationValidator.validate(environment)
        );
    }

    @Test
    void loopbackUrlWithConnectionTargetOverrideDoesNotAllowDefaultCredentials() {
        MockEnvironment environment = validLocalEnvironment()
                .withProperty(
                        "spring.datasource.url",
                        "jdbc:postgresql://localhost:5432/geospatials?host=db.internal"
                );

        assertRejected(environment, "DB_USERNAME", "geospatials");
    }

    @Test
    void localDatabaseDoesNotBypassAdministratorOrCookieValidation() {
        assertRejected(
                validLocalEnvironment().withProperty(
                        "app.security.admin.username", "dev-admin"
                ),
                "ADMIN_USERNAME",
                "dev-admin"
        );
        assertRejected(
                validLocalEnvironment().withProperty(
                        "server.servlet.session.cookie.secure", "false"
                ),
                "SESSION_COOKIE_SECURE",
                null
        );
    }

    @Test
    void knownFallbackCredentialsAreRejectedWithoutEchoingSecrets() {
        assertRejected(
                validProductionEnvironment().withProperty(
                        "spring.datasource.username", "postgres"
                ),
                "DB_USERNAME",
                "postgres"
        );
        assertRejected(
                validProductionEnvironment().withProperty(
                        "spring.datasource.password", "postgres"
                ),
                "DB_PASSWORD",
                "postgres"
        );
        assertRejected(
                validProductionEnvironment().withProperty(
                        "spring.datasource.password", "geospatials"
                ),
                "DB_PASSWORD",
                "geospatials"
        );
        assertRejected(
                validProductionEnvironment().withProperty(
                        "app.security.admin.username", "admin"
                ),
                "ADMIN_USERNAME",
                "admin"
        );
        assertRejected(
                validProductionEnvironment().withProperty(
                        "app.security.admin.password",
                        "local-only-change-this-password"
                ),
                "ADMIN_PASSWORD",
                "local-only-change-this-password"
        );
        assertRejected(
                validProductionEnvironment().withProperty(
                        "app.security.admin.username", "dev-admin"
                ),
                "ADMIN_USERNAME",
                "dev-admin"
        );
        assertRejected(
                validProductionEnvironment().withProperty(
                        "app.security.admin.password",
                        "dev-local-admin-password-change-me"
                ),
                "ADMIN_PASSWORD",
                "dev-local-admin-password-change-me"
        );
    }

    @Test
    void shortAdminPasswordIsRejectedOutsideDev() {
        MockEnvironment environment = validProductionEnvironment()
                .withProperty("app.security.admin.password", "short-password");

        assertRejected(
                environment,
                "ADMIN_PASSWORD",
                "short-password"
        );
    }

    @Test
    void insecureSessionCookieIsRejectedOutsideDevOnly() {
        MockEnvironment production = validProductionEnvironment()
                .withProperty("server.servlet.session.cookie.secure", "false");

        assertRejected(
                production,
                "SESSION_COOKIE_SECURE",
                null
        );

        MockEnvironment dev = new MockEnvironment();
        dev.setActiveProfiles("dev");
        dev.setProperty("server.servlet.session.cookie.secure", "false");
        assertDoesNotThrow(
                () -> DeploymentConfigurationValidator.validate(dev)
        );
    }

    private static MockEnvironment validProductionEnvironment() {
        return new MockEnvironment()
                .withProperty(
                        "spring.datasource.url",
                        "jdbc:postgresql://db.internal:5432/geospatials_prod"
                )
                .withProperty("spring.datasource.username", "app_runtime")
                .withProperty(
                        "spring.datasource.password",
                        "unique-db-password-not-a-default"
                )
                .withProperty("app.security.admin.username", "ops-owner")
                .withProperty(
                        "app.security.admin.password",
                        "unique-admin-password-not-a-default"
                )
                .withProperty("server.servlet.session.cookie.secure", "true");
    }

    private static MockEnvironment validLocalEnvironment() {
        return new MockEnvironment()
                .withProperty(
                        "spring.datasource.url",
                        "jdbc:postgresql://localhost:5432/geospatials"
                )
                .withProperty("spring.datasource.username", "geospatials")
                .withProperty("spring.datasource.password", "geospatials")
                .withProperty("app.security.admin.username", "local-operator")
                .withProperty(
                        "app.security.admin.password",
                        "local-admin-password-change-me"
                )
                .withProperty("server.servlet.session.cookie.secure", "true");
    }

    private static void assertMissing(
            MockEnvironment environment,
            String settingName
    ) {
        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> DeploymentConfigurationValidator.validate(environment)
        );
        assertTrue(exception.getMessage().contains(settingName));
    }

    private static void assertRejected(
            MockEnvironment environment,
            String expectedSetting,
            String secret
    ) {
        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> DeploymentConfigurationValidator.validate(environment)
        );
        assertTrue(exception.getMessage().contains(expectedSetting));
        assertFalse(
                exception.getMessage() == null
                        || exception.getMessage().isBlank()
        );
        if (secret != null) {
            assertFalse(exception.getMessage().contains(secret));
        }
    }
}
