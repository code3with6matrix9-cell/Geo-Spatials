package com.remosens.geospatials.controller.v2;

import com.remosens.geospatials.enums.v2.PublicMapLocationLevel;
import com.remosens.geospatials.service.v2.PublicMapLocationResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end PostgreSQL coverage for the V2 public map queries, filters,
 * privacy response shape, and canonical geography resolver. Docker is required;
 * disabled without a Docker daemon.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class PublicMapPostgresIntegrationTest {

    private static final String DATABASE_USER = "app_test";
    private static final String DATABASE_PASSWORD =
            "integration-test-db-password-not-a-default";
    private static final String TEST_ADMIN_USERNAME = "test-admin";
    private static final String TEST_ADMIN_PASSWORD =
            "test-only-admin-password-not-for-deployment";
    private static final String TEST_OTP_SECRET =
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=";

    private static final UUID INDIA_ID =
            UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID MAHARASHTRA_ID =
            UUID.fromString("10000000-0000-0000-0000-000000000002");
    private static final UUID ASHA_PROFILE_ID =
            UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final UUID HIDDEN_PROFILE_ID =
            UUID.fromString("20000000-0000-0000-0000-000000000002");
    private static final UUID UNVERIFIED_PROFILE_ID =
            UUID.fromString("20000000-0000-0000-0000-000000000003");
    private static final UUID ASHA_PUBLIC_ID =
            UUID.fromString("30000000-0000-0000-0000-000000000001");
    private static final UUID HIDDEN_PUBLIC_ID =
            UUID.fromString("30000000-0000-0000-0000-000000000002");

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName("geospatials")
                    .withUsername(DATABASE_USER)
                    .withPassword(DATABASE_PASSWORD);

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("app.storage.location",
                () -> System.getProperty("java.io.tmpdir")
                        + "/geospatials-v2-public-map-integration-uploads");
        registry.add("app.map.demo-data.enabled", () -> "false");
        registry.add("app.map.import.enabled", () -> "false");
        registry.add("app.security.admin.username", () -> TEST_ADMIN_USERNAME);
        registry.add("app.security.admin.password", () -> TEST_ADMIN_PASSWORD);
        registry.add("app.email.v2.enabled", () -> "false");
        registry.add("app.email.v2.outbox.scheduler-enabled", () -> "false");
        registry.add("app.verification.otp-hash-secret", () -> TEST_OTP_SECRET);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PublicMapLocationResolver locationResolver;

    @BeforeEach
    void resetData() {
        jdbcTemplate.execute("delete from user_profiles");
        jdbcTemplate.execute("delete from email_delivery_outbox");
        jdbcTemplate.execute("delete from email_verification_tokens");
        jdbcTemplate.execute("delete from users");
        jdbcTemplate.execute("delete from geo_state_points");
        jdbcTemplate.execute("delete from geo_country_points");
        jdbcTemplate.execute("delete from geo_states");
        jdbcTemplate.execute("delete from geo_countries");
    }

    @Test
    void publicMapAppliesEligibilityFiltersPaginationAndPrivacy() throws Exception {
        seedGeographyAndProfiles();

        mockMvc.perform(get("/api/v2/map/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.users.length()").value(2))
                .andExpect(jsonPath("$.data.users[0].displayName").value("Asha Rao"))
                .andExpect(jsonPath("$.data.users[0].publicId").value(ASHA_PUBLIC_ID.toString()));

        mockMvc.perform(get("/api/v2/map/users")
                        .param("country", "india")
                        .param("state", "Maharashtra")
                        .param("city", "Pune")
                        .param("accountType", "TRAINER")
                        .param("technology", "GIS")
                        .param("search", "remote"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.users[0].displayName").value("Asha Rao"))
                .andExpect(jsonPath("$.data.users[0].technologies[0]").value("GIS"));

        mockMvc.perform(get("/api/v2/map/users")
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.users.length()").value(1))
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.hasMore").value(true));

        mockMvc.perform(get("/api/v2/map/users")
                        .param("page", "1")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.users.length()").value(1))
                .andExpect(jsonPath("$.data.hasMore").value(false));

        mockMvc.perform(get("/api/v2/map/users").param("search", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        mockMvc.perform(get("/api/v2/map/filters"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountTypes.length()").value(2))
                .andExpect(jsonPath("$.data.countries[0]").value("India"))
                .andExpect(jsonPath("$.data.states[0].name").value("Maharashtra"))
                .andExpect(jsonPath("$.data.cities[0].name").value("Pune"))
                .andExpect(jsonPath("$.data.technologies.length()").value(2));

        mockMvc.perform(get("/api/v2/map/users/" + ASHA_PUBLIC_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publicId").value(ASHA_PUBLIC_ID.toString()))
                .andExpect(jsonPath("$.data.displayName").value("Asha Rao"))
                .andExpect(jsonPath("$.data.email").doesNotExist())
                .andExpect(jsonPath("$.data.mobileNumber").doesNotExist())
                .andExpect(jsonPath("$.data.latitude").doesNotExist())
                .andExpect(jsonPath("$.data.longitude").doesNotExist())
                .andExpect(jsonPath("$.data.userId").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.consentToContact").doesNotExist())
                .andExpect(jsonPath("$.data.notifyOnLaunch").doesNotExist());

        mockMvc.perform(get("/api/v2/map/users/" + HIDDEN_PUBLIC_ID))
                .andExpect(status().isNotFound());
    }

    @Test
    void resolverUsesOnlyVerifiedCanonicalGeographyPoints() {
        seedGeography();

        PublicMapLocationResolver.ResolvedPublicLocation resolved =
                locationResolver.resolve("India", "Maharashtra");
        assertEquals(19.75, resolved.latitude());
        assertEquals(75.71, resolved.longitude());
        assertEquals(PublicMapLocationLevel.STATE, resolved.level());

        assertNull(locationResolver.resolve("India", "Unknown State"));
        assertNull(locationResolver.resolve("Unknown Country", null));
    }

    private void seedGeographyAndProfiles() {
        seedGeography();

        UUID ashaUser = UUID.fromString("40000000-0000-0000-0000-000000000001");
        UUID vikramUser = UUID.fromString("40000000-0000-0000-0000-000000000002");
        UUID hiddenUser = UUID.fromString("40000000-0000-0000-0000-000000000003");
        UUID unverifiedUser = UUID.fromString("40000000-0000-0000-0000-000000000004");

        insertUser(ashaUser, "Asha Rao", "asha@example.com", "TRAINER", true);
        insertUser(vikramUser, "Vikram Singh", "vikram@example.com", "LEARNER", true);
        insertUser(hiddenUser, "Hidden User", "hidden@example.com", "TRAINER", true);
        insertUser(unverifiedUser, "Unverified User", "unverified@example.com",
                "LEARNER", false);

        jdbcTemplate.update(
                "insert into user_profiles ("
                        + "id, user_id, profile_completed, map_visible, country, state, "
                        + "city, public_latitude, public_longitude, public_location_level, "
                        + "public_location_resolved_at, public_id, designation, organisation, "
                        + "bio, institution, description, created_at, updated_at"
                        + ") values (?, ?, true, true, 'India', 'Maharashtra', 'Pune', "
                        + "19.75, 75.71, 'STATE', now(), ?, 'Senior Trainer', 'Geo Org', "
                        + "'Teaches remote sensing.', null, null, now(), now())",
                ASHA_PROFILE_ID,
                ashaUser,
                ASHA_PUBLIC_ID
        );
        jdbcTemplate.update(
                "insert into user_profiles ("
                        + "id, user_id, profile_completed, map_visible, country, state, "
                        + "city, public_latitude, public_longitude, public_location_level, "
                        + "public_location_resolved_at, public_id, institution, description, "
                        + "created_at, updated_at"
                        + ") values (?, ?, true, true, 'India', 'Maharashtra', 'Pune', "
                        + "19.75, 75.71, 'STATE', now(), ?, 'IIT Roorkee', "
                        + "'Learns GIS', now() - interval '1 minute', now() - interval '1 minute')",
                UUID.fromString("20000000-0000-0000-0000-000000000004"),
                vikramUser,
                UUID.fromString("30000000-0000-0000-0000-000000000004")
        );
        jdbcTemplate.update(
                "insert into user_profiles ("
                        + "id, user_id, profile_completed, map_visible, country, state, "
                        + "city, public_latitude, public_longitude, public_location_level, "
                        + "public_location_resolved_at, public_id, created_at, updated_at"
                        + ") values (?, ?, true, false, 'India', 'Maharashtra', 'Pune', "
                        + "19.75, 75.71, 'STATE', now(), ?, now(), now())",
                HIDDEN_PROFILE_ID,
                hiddenUser,
                HIDDEN_PUBLIC_ID
        );
        jdbcTemplate.update(
                "insert into user_profiles ("
                        + "id, user_id, profile_completed, map_visible, country, state, "
                        + "city, public_latitude, public_longitude, public_location_level, "
                        + "public_location_resolved_at, public_id, created_at, updated_at"
                        + ") values (?, ?, true, true, 'India', 'Maharashtra', 'Pune', "
                        + "19.75, 75.71, 'STATE', now(), ?, now(), now())",
                UNVERIFIED_PROFILE_ID,
                unverifiedUser,
                UUID.fromString("30000000-0000-0000-0000-000000000003")
        );

        jdbcTemplate.update(
                "insert into user_profile_technologies (user_profile_id, technology) "
                        + "values (?, 'GIS'), (?, 'REMOTE_SENSING'), (?, 'GIS')",
                ASHA_PROFILE_ID,
                ASHA_PROFILE_ID,
                UUID.fromString("20000000-0000-0000-0000-000000000004")
        );
    }

    private void seedGeography() {
        jdbcTemplate.update(
                "insert into geo_countries ("
                        + "id, iso_alpha2, name, normalized_name, active, "
                        + "created_at, updated_at"
                        + ") values (?, 'IN', 'India', 'india', true, now(), now())",
                INDIA_ID
        );
        jdbcTemplate.update(
                "insert into geo_states ("
                        + "id, country_id, code, name, normalized_name, active, "
                        + "created_at, updated_at"
                        + ") values (?, ?, 'MH', 'Maharashtra', 'maharashtra', true, now(), now())",
                MAHARASHTRA_ID,
                INDIA_ID
        );
        jdbcTemplate.update(
                "insert into geo_country_points ("
                        + "id, country_id, latitude, longitude, algorithm, crs, "
                        + "derived_at, containment_verified"
                        + ") values (?, ?, 22.35, 78.66, 'test', 'EPSG:4326', now(), true)",
                UUID.fromString("50000000-0000-0000-0000-000000000001"),
                INDIA_ID
        );
        jdbcTemplate.update(
                "insert into geo_state_points ("
                        + "id, state_id, latitude, longitude, algorithm, crs, "
                        + "derived_at, containment_verified"
                        + ") values (?, ?, 19.75, 75.71, 'test', 'EPSG:4326', now(), true)",
                UUID.fromString("50000000-0000-0000-0000-000000000002"),
                MAHARASHTRA_ID
        );
    }

    private void insertUser(
            UUID id,
            String fullName,
            String email,
            String accountType,
            boolean emailVerified
    ) {
        jdbcTemplate.update(
                "insert into users ("
                        + "id, full_name, email, password_hash, mobile_number, "
                        + "account_type, email_verified, created_at"
                        + ") values (?, ?, ?, 'hash-value', '+919876543210', ?, ?, now())",
                id,
                fullName,
                email,
                accountType,
                emailVerified
        );
    }
}
