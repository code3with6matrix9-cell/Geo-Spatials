package com.remosens.geospatials.service;

import com.remosens.geospatials.dto.MapAggregatesResponse;
import com.remosens.geospatials.dto.MapFilterOptionsResponse;
import com.remosens.geospatials.dto.LocationVerificationRequest;
import com.remosens.geospatials.dto.MapGroup;
import com.remosens.geospatials.entity.ConsentLinkToken;
import com.remosens.geospatials.entity.GeoCountry;
import com.remosens.geospatials.entity.GeoCountryPoint;
import com.remosens.geospatials.entity.GeoSourceRelease;
import com.remosens.geospatials.entity.GeoState;
import com.remosens.geospatials.entity.GeoStatePoint;
import com.remosens.geospatials.entity.MapConsent;
import com.remosens.geospatials.entity.MemberGeography;
import com.remosens.geospatials.entity.UserLocation;
import com.remosens.geospatials.entity.Learner;
import com.remosens.geospatials.enums.GeographyMatchSource;
import com.remosens.geospatials.enums.GeographyMatchStatus;
import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.enums.ConsentAction;
import com.remosens.geospatials.enums.ConsentScope;
import com.remosens.geospatials.enums.LocationVerificationStatus;
import com.remosens.geospatials.repository.GeoCountryPointRepository;
import com.remosens.geospatials.repository.GeoCountryRepository;
import com.remosens.geospatials.repository.GeoSourceReleaseRepository;
import com.remosens.geospatials.repository.GeoStatePointRepository;
import com.remosens.geospatials.repository.GeoStateRepository;
import com.remosens.geospatials.repository.MapConsentRepository;
import com.remosens.geospatials.repository.MemberGeographyRepository;
import com.remosens.geospatials.repository.UserLocationRepository;
import com.remosens.geospatials.repository.LearnerRepository;
import com.remosens.geospatials.repository.ConsentLinkTokenRepository;
import com.remosens.geospatials.service.GeographyMatchingService;
import com.remosens.geospatials.service.LocationVerificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end validation of the privacy-safe aggregate read path against a disposable
 * PostgreSQL database created by the real Flyway migrations.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class MapAggregateIntegrationTest {

    private static final String TEST_ADMIN_USERNAME = "test-admin";
    private static final String TEST_ADMIN_PASSWORD =
            "test-only-admin-password-not-for-deployment";

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName("geospatials")
                    .withUsername("app_test")
                    .withPassword("integration-test-db-password-not-a-default");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("app.security.admin.username", () -> TEST_ADMIN_USERNAME);
        registry.add("app.security.admin.password", () -> TEST_ADMIN_PASSWORD);
        registry.add("app.storage.location",
                () -> System.getProperty("java.io.tmpdir") + "/geospatials-test-uploads");
        registry.add("app.map.demo-data.enabled", () -> "false");
        registry.add("app.map.import.enabled", () -> "false");
        // The integration test runs against a fresh Flyway-created schema. This proves
        // the migrations (V2-V6), not Hibernate update, represent the complete schema.
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    private AggregateMapService aggregateMapService;
    @Autowired
    private GeographyMatchingService geographyMatchingService;
    @Autowired
    private LocationVerificationService locationVerificationService;
    @Autowired
    private MemberGeographyRepository memberGeographyRepository;
    @Autowired
    private LearnerRepository learnerRepository;
    @Autowired
    private UserLocationRepository userLocationRepository;
    @Autowired
    private ConsentLinkTokenRepository tokenRepository;
    @Autowired
    private MapConsentRepository consentRepository;
    @Autowired
    private GeoCountryRepository countryRepository;
    @Autowired
    private GeoStateRepository stateRepository;
    @Autowired
    private GeoCountryPointRepository countryPointRepository;
    @Autowired
    private GeoStatePointRepository statePointRepository;
    @Autowired
    private GeoSourceReleaseRepository sourceReleaseRepository;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private GeoState uttarPradesh;
    private GeoState maharashtra;
    private final List<UUID> memberIds = new ArrayList<>();

    @BeforeEach
    void seed() {
        aggregateMapService.invalidate();

        GeoSourceRelease release = new GeoSourceRelease();
        release.setProvider("test");
        release.setDataset("india-states");
        release.setVersion("1");
        release.setChecksumSha256("c".repeat(64));
        release.setLicenseId("test-only");
        release = sourceReleaseRepository.save(release);

        GeoCountry india = new GeoCountry();
        india.setIsoAlpha2("IN");
        india.setIsoAlpha3("IND");
        india.setName("India");
        india.setNormalizedName("india");
        india.setSourceRelease(release);
        india = countryRepository.save(india);

        GeoCountryPoint countryPoint = new GeoCountryPoint();
        countryPoint.setCountry(india);
        countryPoint.setLatitude(22.35);
        countryPoint.setLongitude(78.66);
        countryPoint.setAlgorithm("TEST");
        countryPoint.setCrs("EPSG:4326");
        countryPoint.setContainmentVerified(true);
        countryPointRepository.save(countryPoint);

        uttarPradesh = state(release, india, "UP", "Uttar Pradesh", 26.84, 80.94);
        maharashtra = state(release, india, "MH", "Maharashtra", 19.75, 75.71);

        // UP total 7 (4 learners + 3 experts) -> no safe role breakdown.
        seedMembers(uttarPradesh, RegistrantRole.LEARNER, 4);
        seedMembers(uttarPradesh, RegistrantRole.EXPERT, 3);
        // MH total 12 (6 + 6) -> both role groups have a safe complement.
        seedMembers(maharashtra, RegistrantRole.LEARNER, 6);
        seedMembers(maharashtra, RegistrantRole.EXPERT, 6);
    }

    @Test
    void countryAggregateUsesBandsAndSuppressesNoCategory() {
        MapAggregatesResponse response = aggregateMapService.aggregates(null, null, null, null);

        assertEquals("COUNTRY", response.level());
        assertEquals(1, response.groups().size());
        MapGroup group = response.groups().get(0);
        assertEquals("IN", group.country().id());
        assertEquals("10-24", group.countBand());
        assertEquals(2, group.categories().size());
        assertEquals(22.35, group.latitude(), 0.001);
        assertEquals(78.66, group.longitude(), 0.001);
    }

    @Test
    void stateAggregatesSuppressTheSmallStateCategoryBreakdown() {
        MapAggregatesResponse response = aggregateMapService.aggregates("IN", null, null, "STATE");

        assertEquals("STATE", response.level());
        assertEquals(2, response.groups().size());

        MapGroup up = group(response, "UP");
        assertEquals("5-9", up.countBand());
        assertTrue(up.categories().isEmpty(), "total 7 cannot expose a category and a safe complement");

        MapGroup mh = group(response, "MH");
        assertEquals("10-24", mh.countBand());
        assertEquals(2, mh.categories().size());
    }

    @Test
    void roleFilterAppliesComplementarySuppression() {
        MapAggregatesResponse learners =
                aggregateMapService.aggregates("IN", null, "LEARNER", "STATE");

        assertEquals(1, learners.groups().size());
        MapGroup mh = learners.groups().get(0);
        assertEquals("MH", mh.state().id());
        assertEquals("5-9", mh.countBand());
        assertEquals("LEARNER", mh.categories().get(0).role());
    }

    @Test
    void stateFilterReturnsOnlyTheSelectedState() {
        MapAggregatesResponse response = aggregateMapService.aggregates("IN", "UP", null, "STATE");

        assertEquals(1, response.groups().size());
        assertEquals("UP", response.groups().get(0).state().id());
    }

    @Test
    void revocationRemovesTheMemberFromTheNextSnapshot() {
        // Warm the cache with the pre-revocation state.
        MapAggregatesResponse before = aggregateMapService.aggregates("IN", null, "LEARNER", "STATE");
        assertEquals(1, before.groups().size());
        assertEquals("5-9", before.groups().get(0).countBand());

        revokeOne(maharashtra, RegistrantRole.LEARNER);
        aggregateMapService.invalidate();

        MapAggregatesResponse after = aggregateMapService.aggregates("IN", null, "LEARNER", "STATE");
        // MH learner count is now 5 with a complement of 7, so it is still safe.
        assertEquals(1, after.groups().size());
        assertEquals("5-9", after.groups().get(0).countBand());

        revokeOne(maharashtra, RegistrantRole.LEARNER);
        aggregateMapService.invalidate();

        MapAggregatesResponse suppressed = aggregateMapService.aggregates("IN", null, "LEARNER", "STATE");
        // MH learner count is now 4, below the minimum cohort, and UP was already below it.
        assertTrue(suppressed.groups().isEmpty());
        assertTrue(suppressed.suppression().belowThreshold() >= 2);
    }

    @Test
    void filterOptionsListConfiguredGeography() {
        MapFilterOptionsResponse options = aggregateMapService.filterOptions("IN");

        assertEquals(1, options.countries().size());
        assertEquals("IN", options.countries().get(0).id());
        assertEquals(2, options.states().size());
        assertTrue(options.states().stream().anyMatch(state -> "UP".equals(state.id())));
        assertTrue(options.states().stream().anyMatch(state -> "MH".equals(state.id())));
    }

    @Test
    void responseNeverContainsMemberIdentifiers() throws Exception {
        MapAggregatesResponse response = aggregateMapService.aggregates("IN", null, null, "STATE");
        String json = objectMapper.writeValueAsString(response);
        JsonNode tree = objectMapper.readTree(json);

        for (UUID memberId : memberIds) {
            assertFalse(json.contains(memberId.toString()),
                    "aggregate response must not contain member ids");
        }
        assertFalse(json.contains("ownerId"));
        assertFalse(json.contains("email"));
        assertFalse(json.contains("phone"));
        assertFalse(json.contains("private-member@example.invalid"));
        assertFalse(json.contains("+15550101"));
        assertFalse(json.contains("raw-member-consent-token"));
        assertFalse(json.contains("12.345678"));
        assertFalse(json.contains("98.765432"));
        assertEquals(6, tree.size());
        assertTrue(tree.has("snapshotId"));
        assertTrue(tree.has("snapshotAt"));
        assertTrue(tree.has("level"));
        assertTrue(tree.has("filters"));
        assertTrue(tree.has("groups"));
        assertTrue(tree.has("suppression"));
        JsonNode group = tree.get("groups").get(0);
        assertEquals(6, group.size());
        assertTrue(group.has("country"));
        assertTrue(group.has("state"));
        assertTrue(group.has("latitude"));
        assertTrue(group.has("longitude"));
        assertTrue(group.has("countBand"));
        assertTrue(group.has("categories"));
        assertNotNull(response.groups().get(0).latitude());
    }

    @Test
    void freshFlywaySchemaCreatesRegistrationGalleryAndOutboxTablesAndValidates() {
        assertEquals(10, jdbcTemplate.queryForObject(
                "SELECT MAX(version::integer) FROM flyway_schema_history WHERE success = TRUE",
                Integer.class));
        assertEquals(0L, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_profiles", Long.class));
        assertEquals(0L, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM learners", Long.class));
        assertEquals(0L, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM gallery_files", Long.class));
        assertEquals(0L, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM email_delivery_outbox", Long.class));
    }

    @Test
    void publicAggregatesAreGetOnly() throws Exception {
        mockMvc.perform(get("/api/v1/map/aggregates"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/map/filter-options"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/map/aggregates"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registrationAndPublicGalleryRemainAvailable() throws Exception {
        mockMvc.perform(get("/api/v1/gallery/events"))
                .andExpect(status().isOk());

        String email = "registration-" + UUID.randomUUID() + "@example.invalid";
        String request = """
                {
                  "fullName":"Test Learner",
                  "email":"%s",
                  "phone":"+15550101",
                  "city":"Delhi",
                  "state":"Delhi",
                  "country":"India",
                  "technologies":["GIS"],
                  "consentToContact":true,
                  "notifyOnLaunch":true,
                  "currentStatus":"UNDERGRADUATE",
                  "institution":"Test University",
                  "fieldOfStudy":"Geography",
                  "experienceLevel":"BEGINNER",
                  "learningMode":"ONLINE",
                  "learningGoal":"START_CAREER"
                }
                """.formatted(email);

        String response = mockMvc.perform(post("/api/v1/registrations/learners")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("LEARNER"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertFalse(response.contains(email));
        assertFalse(response.contains("+15550101"));
        assertFalse(response.contains("Test Learner"));
        assertFalse(response.contains("\"id\""));

        Learner registered = learnerRepository.findAll().stream()
                .filter(candidate -> email.equals(candidate.getEmail()))
                .findFirst()
                .orElseThrow();
        geographyMatchingService.match(
                RegistrantRole.LEARNER, registered.getId(), "India", "Uttar Pradesh", null);
        locationVerificationService.verify(
                RegistrantRole.LEARNER,
                registered.getId(),
                new LocationVerificationRequest(
                        LocationVerificationStatus.PENDING, null, null, null, null, null),
                "admin");
        assertTrue(consentRepository.findByOwnerTypeAndOwnerId(
                RegistrantRole.LEARNER, registered.getId()).isEmpty());
    }

    @Test
    void adminMapRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/admin/map/matches/pending"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminMapAcceptsBasicAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/admin/map/matches/pending")
                        .with(httpBasic(TEST_ADMIN_USERNAME, TEST_ADMIN_PASSWORD)))
                .andExpect(status().isOk());
    }

    @Test
    void crossOriginAdminWriteIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/admin/map/consent-links")
                        .with(httpBasic(TEST_ADMIN_USERNAME, TEST_ADMIN_PASSWORD))
                        .header("Origin", "https://evil.example")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void browserSessionRequiresCsrfAndSupportsLoginAndLogout() throws Exception {
        MockHttpSession session = new MockHttpSession();
        Csrf csrf = fetchCsrf(session);

        mockMvc.perform(get("/api/v1/admin/map/matches/pending").session(session))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/admin/session/login")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test-admin\",\"password\":\"test-only-admin-password-not-for-deployment\"}"))
                .andExpect(status().isForbidden());

        String loginBody = mockMvc.perform(post("/api/v1/admin/session/login")
                        .session(session)
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test-admin\",\"password\":\"test-only-admin-password-not-for-deployment\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("test-admin"))
                .andExpect(jsonPath("$.csrf.token").isNotEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Csrf authenticatedCsrf = readCsrf(loginBody);

        mockMvc.perform(get("/api/v1/admin/map/matches/pending").session(session))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/admin/session/logout").session(session))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/admin/session/logout")
                        .session(session)
                        .header(authenticatedCsrf.headerName(), authenticatedCsrf.token()))
                .andExpect(status().isNoContent());
        assertTrue(session.isInvalid());

        mockMvc.perform(get("/api/v1/admin/map/matches/pending"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sessionAdminWriteWithoutCsrfIsRejectedButValidCsrfReachesTheOperation() throws Exception {
        MockHttpSession session = new MockHttpSession();
        Csrf csrf = fetchCsrf(session);
        String loginBody = mockMvc.perform(post("/api/v1/admin/session/login")
                        .session(session)
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test-admin\",\"password\":\"test-only-admin-password-not-for-deployment\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Csrf authenticatedCsrf = readCsrf(loginBody);

        String request = """
                {"ownerType":"LEARNER","ownerId":"00000000-0000-0000-0000-000000000001",
                 "action":"GRANT_AGGREGATE","policyVersion":"2026-05"}
                """;

        mockMvc.perform(post("/api/v1/admin/map/consent-links")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden());

        // The valid CSRF token passes security; the synthetic owner then fails the
        // existing owner check with a normal 400 rather than a CSRF 403.
        mockMvc.perform(post("/api/v1/admin/map/consent-links")
                        .session(session)
                        .header(authenticatedCsrf.headerName(), authenticatedCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidAdminLoginIsRejectedWithoutRevealingDetails() throws Exception {
        MockHttpSession session = new MockHttpSession();
        Csrf csrf = fetchCsrf(session);

        mockMvc.perform(post("/api/v1/admin/session/login")
                        .session(session)
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test-admin\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Administrator authentication failed."));
    }

    @Test
    void invalidRefererIsRejectedForAdminWrites() throws Exception {
        MockHttpSession session = new MockHttpSession();
        Csrf csrf = fetchCsrf(session);
        String loginBody = mockMvc.perform(post("/api/v1/admin/session/login")
                        .session(session)
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test-admin\",\"password\":\"test-only-admin-password-not-for-deployment\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Csrf authenticatedCsrf = readCsrf(loginBody);

        mockMvc.perform(post("/api/v1/admin/session/logout")
                        .session(session)
                        .header(authenticatedCsrf.headerName(), authenticatedCsrf.token())
                        .header("Referer", "https://evil.example/admin"))
                .andExpect(status().isForbidden());
    }

    @Test
    void consentConfirmationIsPublicAndRejectsUnknownTokens() throws Exception {
        mockMvc.perform(post("/api/v1/map/consent-links/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"unknown\",\"policyAccepted\":true}"))
                .andExpect(status().isGone());
    }

    @Test
    void healthEndpointRemainsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    private Csrf fetchCsrf(MockHttpSession session) throws Exception {
        String body = mockMvc.perform(get("/api/v1/admin/session/csrf").session(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return readCsrf(body);
    }

    private Csrf readCsrf(String body) {
        JsonNode json = objectMapper.readTree(body);
        JsonNode csrf = json.has("csrf") ? json.get("csrf") : json;
        return new Csrf(
                csrf.get("headerName").asText(),
                csrf.get("token").asText());
    }

    private record Csrf(String headerName, String token) {
    }

    private GeoState state(
            GeoSourceRelease release,
            GeoCountry country,
            String code,
            String name,
            double latitude,
            double longitude) {
        GeoState state = new GeoState();
        state.setCountry(country);
        state.setCode(code);
        state.setName(name);
        state.setNormalizedName(name.toLowerCase());
        state.setSourceRelease(release);
        state = stateRepository.save(state);

        GeoStatePoint point = new GeoStatePoint();
        point.setState(state);
        point.setLatitude(latitude);
        point.setLongitude(longitude);
        point.setAlgorithm("TEST");
        point.setCrs("EPSG:4326");
        point.setContainmentVerified(true);
        statePointRepository.save(point);
        return state;
    }

    private void seedMembers(GeoState state, RegistrantRole role, int count) {
        for (int i = 0; i < count; i++) {
            UUID ownerId = UUID.randomUUID();
            memberIds.add(ownerId);

            MapConsent consent = new MapConsent();
            consent.setOwnerType(role);
            consent.setOwnerId(ownerId);
            consent.grantAggregateConsent(Instant.now(), "test-v1");
            consentRepository.save(consent);

            MemberGeography association = new MemberGeography();
            association.setOwnerType(role);
            association.setOwnerId(ownerId);
            association.setCountry(state.getCountry());
            association.setState(state);
            association.setMatchStatus(GeographyMatchStatus.MATCHED);
            association.setConfidence(1.0);
            association.setMatchSource(GeographyMatchSource.REGISTRATION);
            memberGeographyRepository.save(association);

            if (memberIds.size() == 1) {
                UserLocation privateLocation = new UserLocation();
                privateLocation.setOwnerType(role);
                privateLocation.setOwnerId(ownerId);
                privateLocation.setCountry("India");
                privateLocation.setState("Delhi");
                privateLocation.setCity("Private test location");
                privateLocation.setAddressLine("private-member@example.invalid +15550101");
                privateLocation.setLatitude(12.345678);
                privateLocation.setLongitude(98.765432);
                userLocationRepository.save(privateLocation);

                ConsentLinkToken token = new ConsentLinkToken();
                token.setOwnerType(role);
                token.setOwnerId(ownerId);
                token.setAction(ConsentAction.GRANT_AGGREGATE);
                token.setScope(ConsentScope.AGGREGATE);
                token.setTokenHash(ConsentLinkToken.hashRawToken("raw-member-consent-token"));
                token.setPolicyVersion("test-v1");
                token.setExpiresAt(Instant.now().plus(15, ChronoUnit.MINUTES));
                token.setCreatedBy("test-admin");
                tokenRepository.save(token);
            }
        }
    }

    private void revokeOne(GeoState state, RegistrantRole role) {
        MemberGeography association = memberGeographyRepository.findAll().stream()
                .filter(candidate -> candidate.getOwnerType() == role
                        && candidate.getState() != null
                        && candidate.getState().getId().equals(state.getId()))
                .filter(candidate -> consentRepository
                        .findByOwnerTypeAndOwnerId(candidate.getOwnerType(), candidate.getOwnerId())
                        .map(MapConsent::isAggregateConsent)
                        .orElse(false))
                .findFirst()
                .orElseThrow();
        MapConsent consent = consentRepository
                .findByOwnerTypeAndOwnerId(association.getOwnerType(), association.getOwnerId())
                .orElseThrow();
        consent.revokeAggregateConsent(Instant.now());
        consentRepository.save(consent);
    }

    private MapGroup group(MapAggregatesResponse response, String stateCode) {
        return response.groups().stream()
                .filter(candidate -> candidate.state() != null
                        && stateCode.equals(candidate.state().id()))
                .findFirst()
                .orElseThrow();
    }
}
