package com.remosens.geospatials.service;

import com.remosens.geospatials.entity.GeoSourceRelease;
import com.remosens.geospatials.repository.GeoCountryPointRepository;
import com.remosens.geospatials.repository.GeoCountryRepository;
import com.remosens.geospatials.repository.GeoSourceReleaseRepository;
import com.remosens.geospatials.repository.GeoStatePointRepository;
import com.remosens.geospatials.repository.GeoStateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GeoImportServiceTest {

    @Mock
    private GeoSourceReleaseRepository sourceReleaseRepository;
    @Mock
    private GeoCountryRepository countryRepository;
    @Mock
    private GeoStateRepository stateRepository;
    @Mock
    private GeoCountryPointRepository countryPointRepository;
    @Mock
    private GeoStatePointRepository statePointRepository;
    @Mock
    private AggregateCacheService cacheService;

    private GeoImportService service;

    @BeforeEach
    void setUp() {
        service = new GeoImportService(
                sourceReleaseRepository,
                countryRepository,
                stateRepository,
                countryPointRepository,
                statePointRepository,
                new RepresentativePointService(),
                cacheService,
                new ObjectMapper());
        ReflectionTestUtils.setField(service, "maxFileBytes", 1_000_000L);
        ReflectionTestUtils.setField(service, "maxFeatures", 100);
    }

    @Test
    void oversizedArtifactIsRejectedBeforeParsing() {
        ReflectionTestUtils.setField(service, "maxFileBytes", 10L);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.importGeoJson(metadata("0".repeat(64)),
                        new ByteArrayInputStream(new byte[11])));

        assertTrue(exception.getMessage().contains("maximum file size"));
    }

    @Test
    void checksumMismatchIsRejected() {
        byte[] bytes = "{}".getBytes(StandardCharsets.UTF_8);

        assertThrows(IllegalArgumentException.class,
                () -> service.importGeoJson(metadata("0".repeat(64)),
                        new ByteArrayInputStream(bytes)));
    }

    @Test
    void licenseAndAttributionAreRequired() {
        GeoImportService.ImportMetadata metadata = new GeoImportService.ImportMetadata(
                "geoBoundaries", "IND-ADM1", "1", LocalDate.now(),
                "", "", "", "", "IN", "0".repeat(64), "");

        assertThrows(IllegalArgumentException.class,
                () -> service.importGeoJson(metadata, new ByteArrayInputStream(new byte[0])));
    }

    @Test
    void featureCountLimitIsEnforced() {
        ReflectionTestUtils.setField(service, "maxFeatures", 1);
        whenNoMatchingArtifact();
        String json = featureCollection(
                polygonFeature("ADM0", "India", "IN", "[[[78,20],[79,20],[79,21],[78,20]]]"),
                polygonFeature("ADM0", "Other", "OT", "[[[78,20],[79,20],[79,21],[78,20]]]"));

        assertThrows(IllegalArgumentException.class,
                () -> service.importGeoJson(metadata(sha256(json)), bytes(json)));
    }

    @Test
    void nonWgs84CoordinateSystemIsRejected() {
        whenNoMatchingArtifact();
        String json = """
                {"type":"FeatureCollection",
                 "crs":{"type":"name","properties":{"name":"EPSG:3857"}},
                 "features":[]}
                """;

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.importGeoJson(metadata(sha256(json)), bytes(json)));

        assertTrue(exception.getMessage().contains("WGS84"));
    }

    @Test
    void coordinateOutsideWgs84RangeIsRejected() {
        whenNoMatchingArtifact();
        String json = featureCollection(
                polygonFeature("ADM0", "India", "IN", "[[[200,20],[79,20],[79,21],[200,20]]]"));

        assertThrows(IllegalArgumentException.class,
                () -> service.importGeoJson(metadata(sha256(json)), bytes(json)));
    }

    @Test
    void invalidSelfIntersectingGeometryIsRejected() {
        whenNoMatchingArtifact();
        String json = featureCollection(
                polygonFeature("ADM0", "India", "IN", "[[[78,20],[79,21],[79,20],[78,21],[78,20]]]"));

        assertThrows(IllegalArgumentException.class,
                () -> service.importGeoJson(metadata(sha256(json)), bytes(json)));
    }

    @Test
    void duplicateArtifactIsNotImportedTwice() {
        String json = "{}";
        String checksum = sha256(json);
        GeoSourceRelease existing = new GeoSourceRelease();
        existing.setLicenseId("CC-BY-4.0");
        existing.setAttribution("test attribution");
        existing.setArtifactUrl("https://example.org/source.geojson");
        existing.setLicenseUrl("https://example.org/license");
        existing.setProvider("geoBoundaries");
        existing.setDataset("IND-ADM1");
        existing.setVersion("1");
        existing.setChecksumSha256(checksum);
        when(sourceReleaseRepository.findByProviderAndDatasetAndVersionAndChecksumSha256(
                "geoBoundaries", "IND-ADM1", "1", checksum))
                .thenReturn(Optional.of(existing));

        GeoImportService.ImportResult result = service.importGeoJson(
                metadata(checksum), bytes(json));

        assertTrue(result.alreadyImported());
        assertEquals(0, result.countriesImported());
        assertEquals(0, result.statesImported());
    }

    @Test
    void duplicateArtifactWithDifferentLicenseMetadataIsRejected() {
        String json = "{}";
        String checksum = sha256(json);
        GeoSourceRelease existing = new GeoSourceRelease();
        existing.setLicenseId("OTHER");
        existing.setAttribution("test attribution");
        existing.setProvider("geoBoundaries");
        existing.setDataset("IND-ADM1");
        existing.setVersion("1");
        existing.setChecksumSha256(checksum);
        when(sourceReleaseRepository.findByProviderAndDatasetAndVersionAndChecksumSha256(
                "geoBoundaries", "IND-ADM1", "1", checksum))
                .thenReturn(Optional.of(existing));

        assertThrows(IllegalArgumentException.class,
                () -> service.importGeoJson(metadata(checksum), bytes(json)));
    }

    private GeoImportService.ImportMetadata metadata(String checksum) {
        return new GeoImportService.ImportMetadata(
                "geoBoundaries",
                "IND-ADM1",
                "1",
                LocalDate.of(2026, 1, 1),
                "CC-BY-4.0",
                "https://example.org/license",
                "test attribution",
                "https://example.org/source.geojson",
                "IN",
                checksum,
                "test");
    }

    private void whenNoMatchingArtifact() {
        when(sourceReleaseRepository.findByProviderAndDatasetAndVersionAndChecksumSha256(
                any(), any(), any(), any())).thenReturn(Optional.empty());
    }

    private ByteArrayInputStream bytes(String value) {
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }

    private String featureCollection(String... features) {
        return "{\"type\":\"FeatureCollection\",\"features\":[" + String.join(",", features) + "]}";
    }

    private String polygonFeature(
            String level, String name, String iso, String coordinates) {
        return """
                {"type":"Feature","properties":{"shapeType":"%s","shapeName":"%s","shapeISO":"%s"},
                 "geometry":{"type":"Polygon","coordinates":%s}}
                """.formatted(level, name, iso, coordinates);
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256")
                            .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
