package com.remosens.geospatials.controller.v2;

import com.jayway.jsonpath.JsonPath;
import com.remosens.geospatials.dto.v2.request.RegistrationRequest;
import com.remosens.geospatials.email.v2.EmailService;
import com.remosens.geospatials.email.v2.VerificationEmailContentBuilder;
import com.remosens.geospatials.enums.v2.AccountType;
import com.remosens.geospatials.repository.v2.EmailDeliveryOutboxRepository;
import com.remosens.geospatials.security.v2.V2UserPrincipal;
import com.remosens.geospatials.service.v2.impl.VerificationOutboxTransactionService;
import com.remosens.geospatials.service.v2.impl.VerificationOutboxWorker;
import com.remosens.geospatials.service.v2.impl.VerificationTransactionService;
import com.remosens.geospatials.service.v2.impl.VerificationEmailDispatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end PostgreSQL coverage for OTP-established V2 sessions and
 * authenticated profile completion. Docker is required; these tests are
 * disabled without a Docker daemon.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class ProfilePostgresIntegrationTest {

    private static final String DATABASE_USER = "app_test";
    private static final String DATABASE_PASSWORD =
            "integration-test-db-password-not-a-default";
    private static final String TEST_ADMIN_USERNAME = "test-admin";
    private static final String TEST_ADMIN_PASSWORD =
            "test-only-admin-password-not-for-deployment";
    private static final String TEST_OTP_SECRET =
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=";
    private static final Pattern OTP_PATTERN =
            Pattern.compile("(?m)^\\s*(\\d{6})\\s*$");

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
                        + "/geospatials-v2-profile-integration-uploads");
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
    private VerificationTransactionService transactionService;

    @Autowired
    private VerificationOutboxTransactionService outboxTransactionService;

    @Autowired
    private EmailDeliveryOutboxRepository outboxRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetV2Tables() {
        jdbcTemplate.execute("delete from user_profiles");
        jdbcTemplate.execute("delete from email_delivery_outbox");
        jdbcTemplate.execute("delete from email_verification_tokens");
        jdbcTemplate.execute("delete from users");
    }

    @Test
    void otpSessionCompletesLearnerProfileWithFullReplacementSemantics()
            throws Exception {
        RegisteredUser user = registerAndDeliver("profile-learner");
        MockHttpSession session = verifyAndEstablishSession(user);
        assertEquals(user.userId(), sessionPrincipal(session).userId());

        mockMvc.perform(get("/api/v2/profile/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.userId").value(
                        user.userId().toString()
                ))
                .andExpect(jsonPath("$.data.email").value(user.email()))
                .andExpect(jsonPath("$.data.accountType").value("LEARNER"))
                .andExpect(jsonPath("$.data.profileCompleted").value(false))
                .andExpect(jsonPath("$.data.location").doesNotExist())
                .andExpect(jsonPath("$.data.technologies").isEmpty());

        mockMvc.perform(put("/api/v2/profile/me")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(learnerProfileJson(false)))
                .andExpect(status().isForbidden());

        Csrf csrf = csrfToken(session);
        mockMvc.perform(put("/api/v2/profile/me")
                        .session(session)
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(learnerProfileJson(false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profileCompleted").value(true))
                .andExpect(jsonPath("$.data.completedAt").exists())
                .andExpect(jsonPath("$.data.createdAt").exists())
                .andExpect(jsonPath("$.data.updatedAt").exists())
                .andExpect(jsonPath("$.data.consentToContact").value(true))
                .andExpect(jsonPath("$.data.notifyOnLaunch").value(false))
                .andExpect(jsonPath("$.data.currentStatus").value(
                        "WORKING_PROFESSIONAL"
                ))
                .andExpect(jsonPath("$.data.institution").value("Test College"))
                .andExpect(jsonPath("$.data.fieldOfStudy").value("Geoinformatics"))
                .andExpect(jsonPath("$.data.experienceLevel").value("ADVANCED"))
                .andExpect(jsonPath("$.data.learningMode").value("HYBRID"))
                .andExpect(jsonPath("$.data.learningGoal").value("UPSKILL"))
                .andExpect(jsonPath("$.data.technologies.length()").value(2))
                .andExpect(jsonPath("$.data.location.country").value("India"))
                .andExpect(jsonPath("$.data.location.state").value("Maharashtra"))
                .andExpect(jsonPath("$.data.location.city").value("Pune"))
                .andExpect(jsonPath("$.data.location.source").value("MANUAL"))
                .andExpect(jsonPath("$.data.location.latitude").doesNotExist())
                .andExpect(jsonPath("$.data.location.longitude").doesNotExist())
                .andExpect(jsonPath("$.data.description").value(
                        "First description"
                ));

        UUID profileId = profileIdFor(user.userId());
        assertEquals(1L, count("select count(*) from user_profiles"));
        assertEquals("MANUAL", jdbcTemplate.queryForObject(
                "select location_source from user_profiles where id = ?",
                String.class,
                profileId
        ));
        assertEquals(2L, count(
                "select count(*) from user_profile_technologies "
                        + "where user_profile_id = '" + profileId + "'"
        ));
        assertEquals(0L, count("select count(*) from user_locations"));

        // Full replacement: omitted optional fields become null and
        // collections replace prior values on the same profile row.
        mockMvc.perform(put("/api/v2/profile/me")
                        .session(session)
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(learnerProfileJson(true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fieldOfStudy").doesNotExist())
                .andExpect(jsonPath("$.data.description").doesNotExist())
                .andExpect(jsonPath("$.data.location.state").doesNotExist())
                .andExpect(jsonPath("$.data.currentStatus").value("RESEARCH_SCHOLAR"))
                .andExpect(jsonPath("$.data.technologies.length()").value(1))
                .andExpect(jsonPath("$.data.technologies[0]").value("WEB_GIS"));

        assertEquals(1L, count("select count(*) from user_profiles"));
        assertEquals(profileId, profileIdFor(user.userId()));
        assertEquals(1L, count(
                "select count(*) from user_profile_technologies "
                        + "where user_profile_id = '" + profileId + "'"
        ));

        mockMvc.perform(get("/api/v2/profile/me")
                        .session(session)
                        .param("userId", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(
                        user.userId().toString()
                ))
                .andExpect(jsonPath("$.data.currentStatus").value(
                        "RESEARCH_SCHOLAR"
                ));
    }

    @Test
    void invalidAndExpiredOtpsDoNotEstablishSession()
            throws Exception {
        RegisteredUser user = registerAndDeliver("profile-invalid-otp");

        MvcResult invalidResult = mockMvc.perform(
                        post("/api/v2/email-verification/verify")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(verifyJson(user.email(), "000000")))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertNull(invalidResult.getRequest().getSession(false));
        assertNull(sessionPrincipal(invalidResult.getRequest().getSession(false)));

        RegisteredUser expired = registerAndDeliver("profile-expired-otp");
        jdbcTemplate.update(
                "update email_verification_tokens "
                        + "set expires_at = now() - interval '1 minute' "
                        + "where id = ?",
                expired.tokenId()
        );

        MvcResult expiredResult = mockMvc.perform(
                        post("/api/v2/email-verification/verify")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(verifyJson(expired.email(), expired.otp())))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertNull(expiredResult.getRequest().getSession(false));

        mockMvc.perform(get("/api/v2/profile/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(put("/api/v2/profile/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(learnerProfileJson(false)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void authenticatedButUnverifiedOrNonV2PrincipalIsForbidden()
            throws Exception {
        UUID userId = UUID.randomUUID();
        String email = uniqueEmail("unverified");
        jdbcTemplate.update(
                "insert into users (id, full_name, email, password_hash, "
                        + "mobile_number, account_type, email_verified, created_at) "
                        + "values (?, 'Unverified User', ?, 'hash', '+919876543210', "
                        + "'LEARNER', FALSE, now())",
                userId,
                email
        );
        MockHttpSession session = sessionWithPrincipal(new V2UserPrincipal(
                userId,
                email,
                AccountType.LEARNER
        ));

        mockMvc.perform(get("/api/v2/profile/me").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        Csrf csrf = csrfToken(session);
        mockMvc.perform(put("/api/v2/profile/me")
                        .session(session)
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(learnerProfileJson(false)))
                .andExpect(status().isForbidden());
        assertEquals(0L, count("select count(*) from user_profiles"));
    }

    @Test
    void trainerPartnerAndAcademiaProfilesPersistNormalizedFieldsAndLocations()
            throws Exception {
        for (AccountType accountType : List.of(
                AccountType.TRAINER,
                AccountType.PARTNER,
                AccountType.ACADEMIA
        )) {
            RegisteredUser user = registerAndDeliver(
                    "profile-" + accountType.name().toLowerCase()
            );
            jdbcTemplate.update(
                    "update users set account_type = ? where id = ?",
                    accountType.name(),
                    user.userId()
            );
            // The registration service initially created a LEARNER row; use a
            // fresh verification flow only where the user can be inserted with
            // the intended persisted account type.
            MockHttpSession session = establishSessionForCurrentUser(user);
            Csrf csrf = csrfToken(session);

            mockMvc.perform(put("/api/v2/profile/me")
                            .session(session)
                            .header(csrf.headerName(), csrf.token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(profileJson(accountType)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.profileCompleted").value(true))
                    .andExpect(jsonPath("$.data.accountType").value(
                            accountType.name()
                    ));

            UUID profileId = profileIdFor(user.userId());
            assertEquals(1L, count(
                    "select count(*) from user_profiles "
                            + "where id = '" + profileId + "' "
                            + "and country = 'India' and city = 'Pune'"
            ));
            switch (accountType) {
                case TRAINER -> {
                    assertEquals("TRAINER", jdbcTemplate.queryForObject(
                            "select account_type from users where id = ?",
                            String.class,
                            user.userId()
                    ));
                    assertEquals("BROWSER", jdbcTemplate.queryForObject(
                            "select location_source from user_profiles where id = ?",
                            String.class,
                            profileId
                    ));
                    assertEquals(18.5204, jdbcTemplate.queryForObject(
                            "select latitude from user_profiles where id = ?",
                            Double.class,
                            profileId
                    ), 0.00001);
                    assertEquals(73.8567, jdbcTemplate.queryForObject(
                            "select longitude from user_profiles where id = ?",
                            Double.class,
                            profileId
                    ), 0.00001);
                    assertEquals(2L, count(
                            "select count(*) from user_profile_teaching_formats "
                                    + "where user_profile_id = '" + profileId + "'"
                    ));
                    assertEquals(1L, count(
                            "select count(*) from user_profile_technologies "
                                    + "where user_profile_id = '" + profileId + "'"
                    ));
                    mockMvc.perform(get("/api/v2/profile/me").session(session))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.data.designation").value("Senior Trainer"))
                            .andExpect(jsonPath("$.data.organisation").value("Geo Academy"))
                            .andExpect(jsonPath("$.data.yearsOfExperience").value(12))
                            .andExpect(jsonPath("$.data.linkedinUrl").value(
                                    "https://www.linkedin.com/in/example-trainer"
                            ))
                            .andExpect(jsonPath("$.data.portfolioUrl").value(
                                    "https://portfolio.example.com/trainer"
                            ))
                            .andExpect(jsonPath("$.data.teachingFormats.length()").value(2))
                            .andExpect(jsonPath("$.data.location.latitude").value(18.5204))
                            .andExpect(jsonPath("$.data.location.longitude").value(73.8567));
                }
                case PARTNER -> {
                    assertEquals("PARTNER", jdbcTemplate.queryForObject(
                            "select account_type from users where id = ?",
                            String.class,
                            user.userId()
                    ));
                    assertEquals("MANUAL", jdbcTemplate.queryForObject(
                            "select location_source from user_profiles where id = ?",
                            String.class,
                            profileId
                    ));
                    assertNull(jdbcTemplate.queryForObject(
                            "select latitude from user_profiles where id = ?",
                            Double.class,
                            profileId
                    ));
                    assertEquals(2L, count(
                            "select count(*) from user_profile_sectors "
                                    + "where user_profile_id = '" + profileId + "'"
                    ));
                    assertEquals(2L, count(
                            "select count(*) from user_profile_opportunity_types "
                                    + "where user_profile_id = '" + profileId + "'"
                    ));
                    mockMvc.perform(get("/api/v2/profile/me").session(session))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.data.organisationName").value(
                                    "Geo Partners Pvt Ltd"
                            ))
                            .andExpect(jsonPath("$.data.organisationType").value("STARTUP"))
                            .andExpect(jsonPath("$.data.website").value(
                                    "https://partner.example.com"
                            ))
                            .andExpect(jsonPath("$.data.hiringNeeds").value("GIS analysts"))
                            .andExpect(jsonPath("$.data.sectors.length()").value(2))
                            .andExpect(jsonPath("$.data.opportunityTypes.length()").value(2));
                }
                case ACADEMIA -> {
                    assertEquals("ACADEMIA", jdbcTemplate.queryForObject(
                            "select account_type from users where id = ?",
                            String.class,
                            user.userId()
                    ));
                    assertEquals("MANUAL", jdbcTemplate.queryForObject(
                            "select location_source from user_profiles where id = ?",
                            String.class,
                            profileId
                    ));
                    assertEquals(2L, count(
                            "select count(*) from user_profile_collaboration_interests "
                                    + "where user_profile_id = '" + profileId + "'"
                    ));
                    // Academia does not require technologies.
                    assertEquals(0L, count(
                            "select count(*) from user_profile_technologies "
                                    + "where user_profile_id = '" + profileId + "'"
                    ));
                    mockMvc.perform(get("/api/v2/profile/me").session(session))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.data.institutionName").value(
                                    "Test University"
                            ))
                            .andExpect(jsonPath("$.data.institutionType").value("UNIVERSITY"))
                            .andExpect(jsonPath("$.data.representativeDesignation").value(
                                    "DEAN_HOD"
                            ))
                            .andExpect(jsonPath("$.data.officialWebsite").value(
                                    "https://university.example.com"
                            ))
                            .andExpect(jsonPath("$.data.description").value(
                                    "Academia profile"
                            ))
                            .andExpect(jsonPath("$.data.collaborationInterests.length()").value(2));
                }
                default -> throw new AssertionError(accountType);
            }
        }
    }

    @Test
    void validationRejectsIdentityIncompatibleMissingAndBadLocationFields()
            throws Exception {
        RegisteredUser user = registerAndDeliver("profile-validation");
        MockHttpSession session = verifyAndEstablishSession(user);
        Csrf csrf = csrfToken(session);

        mockMvc.perform(put("/api/v2/profile/me")
                        .session(session)
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "00000000-0000-0000-0000-000000000000",
                                  "email": "other@example.com",
                                  "accountType": "PARTNER",
                                  "consentToContact": true,
                                  "technologies": ["GIS"],
                                  "teachingFormats": ["COURSE"],
                                  "organisationName": "Forbidden Partner",
                                  "location": {
                                    "country": "India",
                                    "city": "Pune",
                                    "source": "MANUAL"
                                  }
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.data.userId").exists())
                .andExpect(jsonPath("$.data.email").exists())
                .andExpect(jsonPath("$.data.accountType").exists())
                .andExpect(jsonPath("$.data.currentStatus").exists())
                .andExpect(jsonPath("$.data.institution").exists())
                .andExpect(jsonPath("$.data.teachingFormats").exists())
                .andExpect(jsonPath("$.data.organisationName").exists());

        mockMvc.perform(put("/api/v2/profile/me")
                        .session(session)
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "consentToContact": true,
                                  "technologies": ["GIS"],
                                  "currentStatus": "WORKING_PROFESSIONAL",
                                  "institution": "Test College",
                                  "experienceLevel": "ADVANCED",
                                  "learningMode": "ONLINE",
                                  "learningGoal": "UPSKILL",
                                  "location": {
                                    "country": "India",
                                    "city": "Pune",
                                    "latitude": 91.0,
                                    "longitude": 73.0,
                                    "accuracyMetres": -1,
                                    "source": "BROWSER"
                                  }
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data['location.latitude']").exists())
                .andExpect(jsonPath("$.data['location.accuracyMetres']").exists());

        mockMvc.perform(put("/api/v2/profile/me")
                        .session(session)
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "consentToContact": true,
                                  "technologies": ["GIS"],
                                  "currentStatus": "WORKING_PROFESSIONAL",
                                  "institution": "Test College",
                                  "experienceLevel": "ADVANCED",
                                  "learningMode": "ONLINE",
                                  "learningGoal": "UPSKILL",
                                  "location": {
                                    "country": "India",
                                    "city": "Pune",
                                    "latitude": 18.5,
                                    "source": "BROWSER"
                                  }
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data['location.latitude']").exists())
                .andExpect(jsonPath("$.data['location.longitude']").exists());

        assertEquals(0L, count("select count(*) from user_profiles"));
    }

    @Test
    void oneUserCannotReadOrOverwriteAnotherUsersProfile()
            throws Exception {
        RegisteredUser first = registerAndDeliver("profile-owner");
        MockHttpSession firstSession = verifyAndEstablishSession(first);
        Csrf firstCsrf = csrfToken(firstSession);
        mockMvc.perform(put("/api/v2/profile/me")
                        .session(firstSession)
                        .header(firstCsrf.headerName(), firstCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(learnerProfileJson(false)))
                .andExpect(status().isOk());

        RegisteredUser second = registerAndDeliver("profile-other");
        MockHttpSession secondSession = verifyAndEstablishSession(second);
        Csrf secondCsrf = csrfToken(secondSession);

        mockMvc.perform(get("/api/v2/profile/me")
                        .session(secondSession)
                        .param("userId", first.userId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(
                        second.userId().toString()
                ))
                .andExpect(jsonPath("$.data.profileCompleted").value(false));

        mockMvc.perform(put("/api/v2/profile/me")
                        .session(secondSession)
                        .param("userId", first.userId().toString())
                        .header(secondCsrf.headerName(), secondCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "%s",
                                  "email": "%s",
                                  "accountType": "LEARNER",
                                  "consentToContact": true,
                                  "technologies": ["GIS"],
                                  "currentStatus": "WORKING_PROFESSIONAL",
                                  "institution": "Wrong",
                                  "experienceLevel": "ADVANCED",
                                  "learningMode": "ONLINE",
                                  "learningGoal": "UPSKILL",
                                  "location": {
                                    "country": "India",
                                    "city": "Pune",
                                    "source": "MANUAL"
                                  }
                                }
                                """.formatted(first.userId(), first.email())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.userId").exists())
                .andExpect(jsonPath("$.data.email").exists());

        assertEquals(1L, count(
                "select count(*) from user_profiles "
                        + "where user_id = '" + first.userId() + "'"
        ));
        assertEquals(0L, count(
                "select count(*) from user_profiles "
                        + "where user_id = '" + second.userId() + "'"
        ));
        assertEquals("Test College", jdbcTemplate.queryForObject(
                "select institution from user_profiles where user_id = ?",
                String.class,
                first.userId()
        ));
    }

    private RegisteredUser registerAndDeliver(String prefix) {
        String email = uniqueEmail(prefix);
        assertTrue(transactionService.registerUser(new RegistrationRequest(
                "Integration Test",
                email,
                "test-password-123",
                "+919876543210",
                AccountType.LEARNER
        )));
        UUID userId = jdbcTemplate.queryForObject(
                "select id from users where email = ?",
                UUID.class,
                email
        );
        UUID tokenId = jdbcTemplate.queryForObject(
                "select id from email_verification_tokens "
                        + "where user_id = ? and used_at is null "
                        + "and revoked_at is null",
                UUID.class,
                userId
        );
        CapturingEmailService emailService = new CapturingEmailService();
        VerificationOutboxWorker worker = new VerificationOutboxWorker(
                outboxRepository,
                outboxTransactionService,
                new VerificationEmailDispatcher(
                        emailService,
                        new VerificationEmailContentBuilder()
                ),
                Clock.systemUTC(),
                20,
                false
        );
        assertEquals(1, worker.processDueMessages());
        String otp = emailService.otpFor(email);
        assertNotNull(otp);
        return new RegisteredUser(userId, email, tokenId, otp);
    }

    private MockHttpSession verifyAndEstablishSession(RegisteredUser user)
            throws Exception {
        MvcResult result = mockMvc.perform(
                        post("/api/v2/email-verification/verify")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(verifyJson(user.email(), user.otp())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.emailVerified").value(true))
                .andReturn();
        MockHttpSession session =
                (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }

    private MockHttpSession establishSessionForCurrentUser(
            RegisteredUser user
    ) throws Exception {
        // The test changed the persisted account type after registration and
        // before OTP verification; the session principal must reflect the
        // database row, and profile APIs must reload it from the database.
        return verifyAndEstablishSession(user);
    }

    private Csrf csrfToken(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v2/auth/csrf").session(session))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        return new Csrf(
                JsonPath.read(body, "$.headerName"),
                JsonPath.read(body, "$.token")
        );
    }

    private MockHttpSession sessionWithPrincipal(V2UserPrincipal principal) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        principal,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_V2_USER"))
                )
        );
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                context
        );
        return session;
    }

    private V2UserPrincipal sessionPrincipal(jakarta.servlet.http.HttpSession session) {
        if (session == null) {
            return null;
        }
        Object context = session.getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY
        );
        if (!(context instanceof SecurityContext securityContext)
                || securityContext.getAuthentication() == null) {
            return null;
        }
        Object principal = securityContext.getAuthentication().getPrincipal();
        return principal instanceof V2UserPrincipal v2 ? v2 : null;
    }

    private UUID profileIdFor(UUID userId) {
        return jdbcTemplate.queryForObject(
                "select id from user_profiles where user_id = ?",
                UUID.class,
                userId
        );
    }

    private long count(String sql) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class);
        return value == null ? 0L : value;
    }

    private static String verifyJson(String email, String otp) {
        return """
                {
                  "email": "%s",
                  "otp": "%s"
                }
                """.formatted(email, otp);
    }

    private static String learnerProfileJson(boolean replacement) {
        if (replacement) {
            return """
                    {
                      "consentToContact": true,
                      "technologies": ["WEB_GIS"],
                      "currentStatus": "RESEARCH_SCHOLAR",
                      "institution": "Updated Institute",
                      "experienceLevel": "INTERMEDIATE",
                      "learningMode": "ONLINE",
                      "learningGoal": "ACADEMIC_RESEARCH",
                      "location": {
                        "country": "India",
                        "city": "Mumbai",
                        "source": "MANUAL"
                      }
                    }
                    """;
        }
        return """
                {
                  "consentToContact": true,
                  "notifyOnLaunch": false,
                  "technologies": ["GIS", "REMOTE_SENSING"],
                  "currentStatus": "WORKING_PROFESSIONAL",
                  "institution": "Test College",
                  "fieldOfStudy": "Geoinformatics",
                  "experienceLevel": "ADVANCED",
                  "learningMode": "HYBRID",
                  "learningGoal": "UPSKILL",
                  "description": "First description",
                  "location": {
                    "country": "India",
                    "state": "Maharashtra",
                    "city": "Pune",
                    "source": "MANUAL"
                  }
                }
                """;
    }

    private static String profileJson(AccountType accountType) {
        return switch (accountType) {
            case TRAINER -> """
                    {
                      "consentToContact": true,
                      "technologies": ["GIS", "DRONE_UAV"],
                      "designation": "Senior Trainer",
                      "organisation": "Geo Academy",
                      "yearsOfExperience": 12,
                      "linkedinUrl": "https://www.linkedin.com/in/example-trainer",
                      "portfolioUrl": "https://portfolio.example.com/trainer",
                      "bio": "Trainer bio",
                      "teachingFormats": ["COURSE", "WORKSHOP"],
                      "location": {
                        "country": "India",
                        "state": "Maharashtra",
                        "city": "Pune",
                        "latitude": 18.5204,
                        "longitude": 73.8567,
                        "accuracyMetres": 12.5,
                        "capturedAt": "2027-01-02T10:15:30Z",
                        "source": "BROWSER"
                      }
                    }
                    """;
            case PARTNER -> """
                    {
                      "consentToContact": true,
                      "technologies": ["GIS", "LIDAR"],
                      "designation": "Partnership Lead",
                      "organisationName": "Geo Partners Pvt Ltd",
                      "organisationType": "STARTUP",
                      "website": "https://partner.example.com",
                      "sectors": ["URBAN_PLANNING", "SMART_CITIES"],
                      "opportunityTypes": ["JOB", "INTERNSHIP"],
                      "hiringNeeds": "GIS analysts",
                      "location": {
                        "country": "India",
                        "state": "Maharashtra",
                        "city": "Pune",
                        "source": "MANUAL"
                      }
                    }
                    """;
            case ACADEMIA -> """
                    {
                      "consentToContact": true,
                      "institutionName": "Test University",
                      "institutionType": "UNIVERSITY",
                      "representativeDesignation": "DEAN_HOD",
                      "collaborationInterests": [
                        "INDUSTRIAL_TRAINING",
                        "RESEARCH_PROJECT_COLLABORATION"
                      ],
                      "officialWebsite": "https://university.example.com",
                      "description": "Academia profile",
                      "location": {
                        "country": "India",
                        "state": "Maharashtra",
                        "city": "Pune",
                        "source": "MANUAL"
                      }
                    }
                    """;
            case LEARNER -> learnerProfileJson(false);
        };
    }

    private static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }

    private static final class CapturingEmailService implements EmailService {

        private final Map<String, String> otpsByRecipient =
                new ConcurrentHashMap<>();

        @Override
        public void sendEmail(String recipient, String subject, String body) {
            Matcher matcher = OTP_PATTERN.matcher(body);
            assertTrue(matcher.find());
            otpsByRecipient.put(recipient, matcher.group(1));
        }

        private String otpFor(String recipient) {
            return otpsByRecipient.get(recipient);
        }
    }

    private record RegisteredUser(
            UUID userId,
            String email,
            UUID tokenId,
            String otp
    ) {
    }

    private record Csrf(String headerName, String token) {
    }
}
