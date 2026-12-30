
package com.remosens.geospatials.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

/**
 * Fails application startup before any repository, migration, or security bean
 * is created when required credentials are missing or still use known local
 * defaults outside an explicit development profile or a local PostgreSQL
 * datasource.
 */
@Configuration
public class DeploymentConfigurationValidator {

    static final String DEV_PROFILE = "dev";
    static final String LOCAL_PROFILE = "local";

    static final int MIN_ADMIN_PASSWORD_LENGTH = 16;

    private static final Set<String> DEVELOPMENT_PROFILES = Set.of(
            DEV_PROFILE,
            LOCAL_PROFILE
    );

    private static final Set<String> KNOWN_DEFAULT_DB_USERNAMES = Set.of(
            "postgres",
            "geospatials"
    );

    private static final Set<String> KNOWN_DEFAULT_DB_PASSWORDS = Set.of(
            "postgres",
            "geospatials"
    );

    private static final Set<String> KNOWN_DEFAULT_ADMIN_USERNAMES = Set.of(
            "admin",
            "dev-admin"
    );

    private static final Set<String> KNOWN_DEFAULT_ADMIN_PASSWORDS = Set.of(
            "local-only-change-this-password",
            "dev-local-admin-password-change-me"
    );

    /**
     * Registered as a static bean factory post-processor so validation runs
     * before DataSource, Flyway, and SecurityConfig beans are instantiated.
     */
    @Bean
    static BeanFactoryPostProcessor deploymentCredentialValidator(
            Environment environment
    ) {
        return beanFactory -> validate(environment);
    }

    static void validate(Environment environment) {

        // Skip deployment credential restrictions only for explicitly
        // activated development profiles.
        if (isDevProfile(environment)) {
            return;
        }

        String dbUrl = requiredProperty(
                environment,
                "spring.datasource.url",
                "DB_URL"
        );

        if (!dbUrl.startsWith("jdbc:postgresql:")) {
            throw new IllegalStateException(
                    "DB_URL must use the PostgreSQL JDBC URL format."
            );
        }

        boolean localDatabase = isLocalDatabaseUrl(dbUrl);

        String dbUsername = requiredProperty(
                environment,
                "spring.datasource.username",
                "DB_USERNAME"
        );

        String dbPassword = requiredProperty(
                environment,
                "spring.datasource.password",
                "DB_PASSWORD"
        );

        if (!localDatabase) {
            rejectKnownDefault(
                    dbUsername,
                    KNOWN_DEFAULT_DB_USERNAMES,
                    "DB_USERNAME"
            );

            rejectKnownDefault(
                    dbPassword,
                    KNOWN_DEFAULT_DB_PASSWORDS,
                    "DB_PASSWORD"
            );
        }

        String adminUsername = requiredProperty(
                environment,
                "app.security.admin.username",
                "ADMIN_USERNAME"
        );

        String adminPassword = requiredProperty(
                environment,
                "app.security.admin.password",
                "ADMIN_PASSWORD"
        );

        rejectKnownDefault(
                adminUsername,
                KNOWN_DEFAULT_ADMIN_USERNAMES,
                "ADMIN_USERNAME"
        );

        rejectKnownDefault(
                adminPassword,
                KNOWN_DEFAULT_ADMIN_PASSWORDS,
                "ADMIN_PASSWORD"
        );

        if (adminPassword.length() < MIN_ADMIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD must contain at least "
                            + MIN_ADMIN_PASSWORD_LENGTH
                            + " characters outside the dev/local profiles."
            );
        }

        boolean secureCookie = environment.getProperty(
                "server.servlet.session.cookie.secure",
                Boolean.class,
                true
        );

        if (!secureCookie) {
            throw new IllegalStateException(
                    "SESSION_COOKIE_SECURE must be true outside the dev/local profiles."
            );
        }
    }

    /**
     * Recognizes both dev and local Spring profiles.
     */
    private static boolean isDevProfile(Environment environment) {
        return Arrays.stream(environment.getActiveProfiles())
                .map(profile -> profile.toLowerCase(Locale.ROOT))
                .anyMatch(DEVELOPMENT_PROFILES::contains);
    }

    /**
     * Detects PostgreSQL loopback database URLs.
     */
    private static boolean isLocalDatabaseUrl(String dbUrl) {
        try {
            URI uri = URI.create(dbUrl.substring("jdbc:".length()));

            String host = uri.getHost();

            if (host == null || hasConnectionTargetOverride(uri.getRawQuery())) {
                return false;
            }

            String normalizedHost = host.toLowerCase(Locale.ROOT);

            if (normalizedHost.startsWith("[")
                    && normalizedHost.endsWith("]")) {
                normalizedHost = normalizedHost.substring(
                        1,
                        normalizedHost.length() - 1
                );
            }

            return normalizedHost.equals("localhost")
                    || normalizedHost.equals("::1")
                    || isIpv4Loopback(normalizedHost);

        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static boolean isIpv4Loopback(String host) {

        String[] octets = host.split("\\.", -1);

        if (octets.length != 4 || !"127".equals(octets[0])) {
            return false;
        }

        for (int index = 1; index < octets.length; index++) {
            try {
                int octet = Integer.parseInt(octets[index]);

                if (octet < 0 || octet > 255) {
                    return false;
                }

            } catch (NumberFormatException exception) {
                return false;
            }
        }

        return true;
    }

    private static boolean hasConnectionTargetOverride(String query) {

        if (query == null) {
            return false;
        }

        return Arrays.stream(query.split("&"))
                .map(parameter -> parameter.split("=", 2)[0])
                .map(parameter ->
                        URLDecoder.decode(
                                parameter,
                                StandardCharsets.UTF_8
                        ).toLowerCase(Locale.ROOT)
                )
                .anyMatch(parameter ->
                        parameter.equals("host")
                                || parameter.equals("hostaddr")
                                || parameter.equals("service")
                );
    }

    private static String requiredProperty(
            Environment environment,
            String propertyName,
            String environmentVariableName
    ) {

        String value = environment.getProperty(propertyName);

        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    environmentVariableName + " must be configured."
            );
        }

        return value.trim();
    }

    private static void rejectKnownDefault(
            String value,
            Set<String> knownDefaults,
            String settingName
    ) {

        if (knownDefaults.contains(value.toLowerCase(Locale.ROOT))) {
            throw new IllegalStateException(
                    settingName
                            + " must not use a known local-development default."
            );
        }
    }
}
