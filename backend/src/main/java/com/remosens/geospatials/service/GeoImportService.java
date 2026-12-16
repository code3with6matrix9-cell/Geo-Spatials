package com.remosens.geospatials.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.remosens.geospatials.entity.GeoCountry;
import com.remosens.geospatials.entity.GeoCountryPoint;
import com.remosens.geospatials.entity.GeoSourceRelease;
import com.remosens.geospatials.entity.GeoState;
import com.remosens.geospatials.entity.GeoStatePoint;
import com.remosens.geospatials.repository.GeoCountryPointRepository;
import com.remosens.geospatials.repository.GeoCountryRepository;
import com.remosens.geospatials.repository.GeoSourceReleaseRepository;
import com.remosens.geospatials.repository.GeoStatePointRepository;
import com.remosens.geospatials.repository.GeoStateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Imports an approved boundary GeoJSON artifact. The importer records full source
 * provenance and derives representative points; it does not download anything and it
 * does not import member data.
 *
 * <p>Imports are deliberately strict: bounded size/feature count, required license and
 * attribution metadata, required checksum, valid Polygon/MultiPolygon geometry, WGS84
 * coordinate ranges, and duplicate-artifact protection. Validation failures roll back the
 * transaction; no partial import is committed.</p>
 */
@Service
@RequiredArgsConstructor
public class GeoImportService {

    private static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");
    private static final Pattern ISO2 = Pattern.compile("[A-Za-z]{2}");
    private static final Set<String> WGS84_CRS_NAMES = Set.of(
            "EPSG:4326",
            "CRS84",
            "OGC:CRS84",
            "URN:OGC:DEF:CRS:OGC:1.3:CRS84",
            "URN:OGC:DEF:CRS:EPSG::4326",
            "HTTP://WWW.OPENGIS.NET/DEF/CRS/EPSG/0/4326");

    private final GeoSourceReleaseRepository sourceReleaseRepository;
    private final GeoCountryRepository countryRepository;
    private final GeoStateRepository stateRepository;
    private final GeoCountryPointRepository countryPointRepository;
    private final GeoStatePointRepository statePointRepository;
    private final RepresentativePointService representativePointService;
    private final AggregateCacheService cacheService;
    private final ObjectMapper objectMapper;

    @Value("${app.map.import.max-file-bytes:26214400}")
    private long maxFileBytes;

    @Value("${app.map.import.max-features:10000}")
    private int maxFeatures;

    @Transactional
    public ImportResult importGeoJson(ImportMetadata metadata, InputStream input) {
        validateMetadata(metadata);

        byte[] bytes = readLimited(input);
        String checksum = sha256(bytes);
        String expectedChecksum = metadata.checksumSha256().trim().toLowerCase(Locale.ROOT);
        if (!checksum.equals(expectedChecksum)) {
            throw new IllegalArgumentException("GeoJSON checksum does not match the supplied checksum");
        }

        Optional<GeoSourceRelease> existing = sourceReleaseRepository
                .findByProviderAndDatasetAndVersionAndChecksumSha256(
                        metadata.provider().trim(),
                        metadata.dataset().trim(),
                        metadata.version().trim(),
                        checksum);

        if (existing.isPresent()) {
            // The exact same artifact was already imported. Do not create duplicate
            // countries/states or silently change provenance metadata.
            validateReleaseMetadata(existing.get(), metadata);
            return new ImportResult(
                    existing.get().getId(), 0, 0, 0, checksum, true);
        }

        JsonNode root = parseRoot(bytes);
        if (!"FeatureCollection".equals(root.path("type").asText())) {
            throw new IllegalArgumentException("GeoJSON must be a FeatureCollection");
        }
        validateCoordinateSystem(root);
        JsonNode features = root.path("features");
        if (!features.isArray()) {
            throw new IllegalArgumentException("GeoJSON must contain a features array");
        }
        if (features.size() > maxFeatures) {
            throw new IllegalArgumentException(
                    "GeoJSON contains more than the configured maximum of " + maxFeatures + " features");
        }

        GeoSourceRelease release = createRelease(metadata, checksum);

        int countries = 0;
        int states = 0;
        int skipped = 0;

        int featureIndex = 0;
        for (JsonNode feature : features) {
            featureIndex++;
            if (!"Feature".equals(feature.path("type").asText())) {
                throw new IllegalArgumentException(
                        "GeoJSON feature " + featureIndex + " is not a Feature");
            }

            JsonNode properties = feature.path("properties");
            JsonNode geometry = feature.get("geometry");
            if (geometry == null || geometry.isNull()) {
                skipped++;
                continue;
            }
            if (!properties.isObject()) {
                throw new IllegalArgumentException(
                        "GeoJSON feature " + featureIndex + " has no properties object");
            }

            String geometryType = geometry.path("type").asText();
            if (!"Polygon".equals(geometryType) && !"MultiPolygon".equals(geometryType)) {
                throw new IllegalArgumentException(
                        "GeoJSON feature " + featureIndex + " must use a Polygon or MultiPolygon geometry");
            }
            try {
                representativePointService.validateStrict(geometry.toString());
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(
                        "GeoJSON feature " + featureIndex + " has invalid geometry: " + ex.getMessage());
            }

            String level = firstText(properties, "shapeType", "level");
            String name = firstText(properties, "shapeName", "name");
            String iso = firstText(properties, "shapeISO", "iso2", "iso");
            String externalId = firstText(properties, "shapeID", "id");
            if (name == null || level == null) {
                skipped++;
                continue;
            }

            RepresentativePointService.DerivedPoint point;
            try {
                point = representativePointService.deriveFromGeoJson(geometry.toString());
            } catch (RuntimeException ex) {
                throw new IllegalArgumentException(
                        "GeoJSON feature " + featureIndex + " could not produce a representative point");
            }

            if (level.toUpperCase(Locale.ROOT).contains("ADM0")) {
                String iso2 = iso != null ? iso : metadata.countryIso2();
                iso2 = requireIso2(iso2, "ADM0 feature " + featureIndex);
                requireText(name, 120, "country name");
                GeoCountry country = upsertCountry(iso2, name, release);
                upsertCountryPoint(country, point, checksum, release);
                countries++;
            } else if (level.toUpperCase(Locale.ROOT).contains("ADM1")) {
                String countryIso2 = requireIso2(
                        metadata.countryIso2(), "ADM1 import metadata countryIso2");
                requireText(name, 160, "state name");
                GeoCountry country = countryRepository
                        .findByIsoAlpha2IgnoreCase(countryIso2)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Import the ADM0 country before its ADM1 states: " + countryIso2));
                String code = stateCode(iso, externalId, name);
                requireText(code, 24, "state code");
                if (externalId != null) {
                    requireText(externalId, 160, "state external id");
                }
                GeoState state = upsertState(country, code, name, externalId, release);
                upsertStatePoint(state, point, checksum, release);
                states++;
            } else {
                skipped++;
            }
        }

        cacheService.invalidate();
        return new ImportResult(release.getId(), countries, states, skipped, checksum, false);
    }

    private byte[] readLimited(InputStream input) {
        if (input == null) {
            throw new IllegalArgumentException("A GeoJSON input stream is required");
        }
        long limit = Math.max(1, maxFileBytes);
        try {
            byte[] bytes = input.readNBytes((int) Math.min(Integer.MAX_VALUE - 8L, limit + 1));
            if (bytes.length > limit) {
                throw new IllegalArgumentException(
                        "GeoJSON exceeds the configured maximum file size of " + limit + " bytes");
            }
            return bytes;
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not read the GeoJSON artifact", ex);
        }
    }

    private JsonNode parseRoot(byte[] bytes) {
        try {
            JsonNode root = objectMapper.readTree(new String(bytes, StandardCharsets.UTF_8));
            if (root == null || root.isNull()) {
                throw new IllegalArgumentException("Invalid GeoJSON document");
            }
            return root;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            // Avoid echoing parser excerpts that might contain untrusted source content.
            throw new IllegalArgumentException("Invalid GeoJSON document");
        }
    }

    private void validateCoordinateSystem(JsonNode root) {
        JsonNode crs = root.get("crs");
        if (crs == null || crs.isNull()) {
            return;
        }

        JsonNode name = crs.path("properties").path("name");
        if (!"name".equals(crs.path("type").asText())
                || !name.isTextual()
                || !WGS84_CRS_NAMES.contains(name.asText().trim().toUpperCase(Locale.ROOT))) {
            throw new IllegalArgumentException("GeoJSON coordinate system must be WGS84 longitude/latitude");
        }
    }

    private void validateMetadata(ImportMetadata metadata) {
        if (metadata == null) {
            throw new IllegalArgumentException("Import metadata is required");
        }
        requireText(metadata.provider(), 60, "provider");
        requireText(metadata.dataset(), 80, "dataset");
        requireText(metadata.version(), 80, "version");
        requireText(metadata.licenseId(), 80, "license id");
        requireText(metadata.attribution(), 800, "attribution");
        requireText(metadata.checksumSha256(), 64, "checksum");
        if (!SHA256.matcher(metadata.checksumSha256().trim()).matches()) {
            throw new IllegalArgumentException("checksumSha256 must be a 64-character SHA-256 hex value");
        }
        validateOptionalUrl(metadata.licenseUrl(), 300, "licenseUrl");
        validateOptionalUrl(metadata.artifactUrl(), 600, "artifactUrl");
        if (metadata.notes() != null) {
            requireText(metadata.notes(), 1000, "notes");
        }
        if (metadata.countryIso2() != null && !metadata.countryIso2().isBlank()) {
            requireIso2(metadata.countryIso2(), "countryIso2");
        }
    }

    private void validateReleaseMetadata(GeoSourceRelease release, ImportMetadata metadata) {
        if (!Objects.equals(release.getLicenseId(), metadata.licenseId())
                || !Objects.equals(release.getLicenseUrl(), metadata.licenseUrl())
                || !Objects.equals(release.getAttribution(), metadata.attribution())
                || !Objects.equals(release.getArtifactUrl(), metadata.artifactUrl())) {
            throw new IllegalArgumentException(
                    "The same artifact checksum is already registered with different license or attribution metadata");
        }
    }

    private static void validateOptionalUrl(String value, int maxLength, String field) {
        if (value == null || value.isBlank()) {
            return;
        }
        requireText(value, maxLength, field);
        try {
            URI uri = URI.create(value.trim());
            if (uri.getScheme() == null
                    || (!"https".equalsIgnoreCase(uri.getScheme())
                    && !"http".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null) {
                throw new IllegalArgumentException(field + " must be an absolute http(s) URL");
            }
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(field + " must be an absolute http(s) URL");
        }
    }

    private static void requireText(String value, int maxLength, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        if (value.trim().length() > maxLength) {
            throw new IllegalArgumentException(field + " exceeds the maximum length of " + maxLength);
        }
    }

    private static String requireIso2(String value, String field) {
        if (value == null || !ISO2.matcher(value.trim()).matches()) {
            throw new IllegalArgumentException(field + " must be a two-letter ISO 3166-1 alpha-2 code");
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private GeoSourceRelease createRelease(ImportMetadata metadata, String checksum) {
        GeoSourceRelease release = new GeoSourceRelease();
        release.setProvider(metadata.provider().trim());
        release.setDataset(metadata.dataset().trim());
        release.setVersion(metadata.version().trim());
        release.setReleaseDate(metadata.releaseDate());
        release.setLicenseId(metadata.licenseId().trim());
        release.setLicenseUrl(trimToNull(metadata.licenseUrl()));
        release.setAttribution(metadata.attribution().trim());
        release.setArtifactUrl(trimToNull(metadata.artifactUrl()));
        release.setChecksumSha256(checksum);
        release.setNotes(trimToNull(metadata.notes()));
        return sourceReleaseRepository.save(release);
    }

    private GeoCountry upsertCountry(String iso2, String name, GeoSourceRelease release) {
        GeoCountry country = countryRepository.findByIsoAlpha2IgnoreCase(iso2)
                .orElseGet(GeoCountry::new);
        country.setIsoAlpha2(iso2.trim().toUpperCase(Locale.ROOT));
        country.setName(name.trim());
        country.setNormalizedName(normalize(name));
        country.setActive(true);
        country.setSourceRelease(release);
        return countryRepository.save(country);
    }

    private GeoState upsertState(
            GeoCountry country,
            String code,
            String name,
            String externalId,
            GeoSourceRelease release) {

        GeoState state = stateRepository.findByCountryIdAndCodeIgnoreCase(country.getId(), code)
                .orElseGet(GeoState::new);
        state.setCountry(country);
        state.setCode(code.trim().toUpperCase(Locale.ROOT));
        state.setName(name.trim());
        state.setNormalizedName(normalize(name));
        state.setBoundaryExternalId(trimToNull(externalId));
        state.setActive(true);
        state.setSourceRelease(release);
        return stateRepository.save(state);
    }

    private void upsertCountryPoint(
            GeoCountry country,
            RepresentativePointService.DerivedPoint point,
            String checksum,
            GeoSourceRelease release) {

        GeoCountryPoint entity = countryPointRepository.findByCountryId(country.getId())
                .orElseGet(GeoCountryPoint::new);
        entity.setCountry(country);
        entity.setLatitude(point.latitude());
        entity.setLongitude(point.longitude());
        entity.setAlgorithm(point.algorithm());
        entity.setCrs(point.crs());
        entity.setSourceChecksum(checksum);
        entity.setSourceRelease(release);
        entity.setLibraryVersion("jts+proj4j");
        entity.setContainmentVerified(point.containmentVerified());
        countryPointRepository.save(entity);
    }

    private void upsertStatePoint(
            GeoState state,
            RepresentativePointService.DerivedPoint point,
            String checksum,
            GeoSourceRelease release) {

        GeoStatePoint entity = statePointRepository.findByStateId(state.getId())
                .orElseGet(GeoStatePoint::new);
        entity.setState(state);
        entity.setLatitude(point.latitude());
        entity.setLongitude(point.longitude());
        entity.setAlgorithm(point.algorithm());
        entity.setCrs(point.crs());
        entity.setSourceChecksum(checksum);
        entity.setSourceRelease(release);
        entity.setLibraryVersion("jts+proj4j");
        entity.setContainmentVerified(point.containmentVerified());
        statePointRepository.save(entity);
    }

    private static String stateCode(String iso, String externalId, String name) {
        if (iso != null && !iso.isBlank()) {
            String value = iso.trim();
            int dash = value.lastIndexOf('-');
            return dash >= 0 ? value.substring(dash + 1) : value;
        }
        if (externalId != null && !externalId.isBlank()) {
            return externalId.trim();
        }
        return normalize(name).replace(' ', '-').toUpperCase(Locale.ROOT);
    }

    private static String firstText(JsonNode node, String... names) {
        for (String name : names) {
            JsonNode value = node.get(name);
            if (value != null && !value.isNull() && !value.asText().isBlank()) {
                return value.asText();
            }
        }
        return null;
    }

    private static String normalize(String value) {
        return GeographyNormalizer.normalize(value);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    public record ImportMetadata(
            String provider,
            String dataset,
            String version,
            LocalDate releaseDate,
            String licenseId,
            String licenseUrl,
            String attribution,
            String artifactUrl,
            String countryIso2,
            String checksumSha256,
            String notes) {
    }

    public record ImportResult(
            UUID sourceReleaseId,
            int countriesImported,
            int statesImported,
            int skippedFeatures,
            String checksumSha256,
            boolean alreadyImported) {
    }
}
