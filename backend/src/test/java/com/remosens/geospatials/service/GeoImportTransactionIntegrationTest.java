package com.remosens.geospatials.service;

import com.remosens.geospatials.repository.GeoCountryRepository;
import com.remosens.geospatials.repository.GeoSourceReleaseRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class GeoImportTransactionIntegrationTest {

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
                () -> System.getProperty("java.io.tmpdir") + "/geospatials-import-test-uploads");
        registry.add("app.map.demo-data.enabled", () -> "false");
        registry.add("app.map.import.enabled", () -> "false");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    private GeoImportService geoImportService;
    @Autowired
    private GeoSourceReleaseRepository sourceReleaseRepository;
    @Autowired
    private GeoCountryRepository countryRepository;

    @Test
    void invalidLaterFeatureRollsBackEarlierWrites() throws Exception {
        String geoJson = """
                {"type":"FeatureCollection","features":[
                  {"type":"Feature",
                   "properties":{"shapeType":"ADM0","shapeName":"Rollback Test","shapeISO":"ZZ"},
                   "geometry":{"type":"Polygon","coordinates":[[[78,20],[79,20],[79,21],[78,20]]]}},
                  {"type":"Feature",
                   "properties":{"shapeType":"ADM0","shapeName":"Invalid Test","shapeISO":"YY"},
                   "geometry":{"type":"Point","coordinates":[78.5,20.5]}}
                ]}
                """;
        long releasesBefore = sourceReleaseRepository.count();
        long countriesBefore = countryRepository.count();
        GeoImportService.ImportMetadata metadata = new GeoImportService.ImportMetadata(
                "test-provider",
                "rollback-test",
                "1",
                LocalDate.of(2026, 1, 1),
                "test-license",
                "https://example.org/license",
                "Test attribution",
                "https://example.org/artifact.geojson",
                "ZZ",
                sha256(geoJson),
                null);

        assertThrows(IllegalArgumentException.class, () -> geoImportService.importGeoJson(
                metadata, new ByteArrayInputStream(geoJson.getBytes(StandardCharsets.UTF_8))));

        assertEquals(releasesBefore, sourceReleaseRepository.count());
        assertEquals(countriesBefore, countryRepository.count());
        assertTrue(countryRepository.findByIsoAlpha2IgnoreCase("ZZ").isEmpty());
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256")
                        .digest(value.getBytes(StandardCharsets.UTF_8)));
    }
}
