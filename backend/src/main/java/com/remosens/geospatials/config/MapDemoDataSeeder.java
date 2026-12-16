package com.remosens.geospatials.config;

import com.remosens.geospatials.entity.GeoCountry;
import com.remosens.geospatials.entity.GeoCountryPoint;
import com.remosens.geospatials.entity.GeoSourceRelease;
import com.remosens.geospatials.entity.GeoState;
import com.remosens.geospatials.entity.GeoStatePoint;
import com.remosens.geospatials.entity.MapConsent;
import com.remosens.geospatials.entity.MemberGeography;
import com.remosens.geospatials.enums.GeographyMatchSource;
import com.remosens.geospatials.enums.GeographyMatchStatus;
import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.repository.GeoCountryPointRepository;
import com.remosens.geospatials.repository.GeoCountryRepository;
import com.remosens.geospatials.repository.GeoSourceReleaseRepository;
import com.remosens.geospatials.repository.GeoStatePointRepository;
import com.remosens.geospatials.repository.GeoStateRepository;
import com.remosens.geospatials.repository.MapConsentRepository;
import com.remosens.geospatials.repository.MemberGeographyRepository;
import com.remosens.geospatials.service.GeographyNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Local demonstration data. Disabled by default and never intended for production.
 *
 * <p>It seeds canonical India/state reference points and synthetic consenting members so
 * the map can be exercised end to end without real member data. Synthetic owners are not
 * registration rows and are not discoverable through any public endpoint.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.map.demo-data.enabled", havingValue = "true")
public class MapDemoDataSeeder implements ApplicationRunner {

    private static final String DEMO_PROVIDER = "DEMO";
    private static final String DEMO_DATASET = "synthetic-india-states";

    private final GeoSourceReleaseRepository sourceReleaseRepository;
    private final GeoCountryRepository countryRepository;
    private final GeoStateRepository stateRepository;
    private final GeoCountryPointRepository countryPointRepository;
    private final GeoStatePointRepository statePointRepository;
    private final MapConsentRepository consentRepository;
    private final MemberGeographyRepository memberGeographyRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (memberGeographyRepository.count() > 0) {
            log.info("Map demo data already present; skipping seed.");
            return;
        }

        GeoSourceRelease release = seedRelease();
        GeoCountry india = seedCountry(release);
        seedState(release, india, "UP", "Uttar Pradesh", 26.8467, 80.9462,
                counts(12, 8, 6, 4));
        seedState(release, india, "MH", "Maharashtra", 19.7515, 75.7139,
                counts(9, 5, 3, 2));
        seedState(release, india, "KA", "Karnataka", 15.3173, 75.7139,
                counts(4, 2, 1, 0));
        seedState(release, india, "TN", "Tamil Nadu", 11.1271, 78.6569,
                counts(6, 4, 2, 1));
        seedState(release, india, "DL", "Delhi", 28.7041, 77.1025,
                counts(3, 2, 1, 0));
        seedState(release, india, "WB", "West Bengal", 22.9868, 87.8550,
                counts(1, 1, 1, 0));

        log.warn("Seeded SYNTHETIC map demo data. Do not enable app.map.demo-data in production.");
    }

    private GeoSourceRelease seedRelease() {
        String checksum = sha256("geospatials-demo-seed-v1");
        return sourceReleaseRepository
                .findByProviderAndDatasetAndVersionAndChecksumSha256(DEMO_PROVIDER, DEMO_DATASET, "1", checksum)
                .orElseGet(() -> {
                    GeoSourceRelease release = new GeoSourceRelease();
                    release.setProvider(DEMO_PROVIDER);
                    release.setDataset(DEMO_DATASET);
                    release.setVersion("1");
                    release.setLicenseId("SYNTHETIC-DEMO");
                    release.setAttribution("Synthetic demonstration reference points; not authoritative boundaries.");
                    release.setChecksumSha256(checksum);
                    release.setNotes("Disabled by default. Replace with a licensed geoBoundaries import.");
                    return sourceReleaseRepository.save(release);
                });
    }

    private GeoCountry seedCountry(GeoSourceRelease release) {
        GeoCountry country = countryRepository.findByIsoAlpha2IgnoreCase("IN")
                .orElseGet(GeoCountry::new);
        country.setIsoAlpha2("IN");
        country.setIsoAlpha3("IND");
        country.setName("India");
        country.setNormalizedName("india");
        country.setActive(true);
        country.setSourceRelease(release);
        GeoCountry saved = countryRepository.save(country);

        GeoCountryPoint point = countryPointRepository.findByCountryId(saved.getId())
                .orElseGet(GeoCountryPoint::new);
        point.setCountry(saved);
        point.setLatitude(22.3511);
        point.setLongitude(78.6677);
        point.setAlgorithm("DEMO_SEED");
        point.setCrs("EPSG:4326");
        point.setSourceChecksum(release.getChecksumSha256());
        point.setSourceRelease(release);
        point.setLibraryVersion("demo");
        point.setContainmentVerified(false);
        countryPointRepository.save(point);
        return saved;
    }

    private void seedState(
            GeoSourceRelease release,
            GeoCountry country,
            String code,
            String name,
            double latitude,
            double longitude,
            int[] roleCounts) {

        GeoState state = stateRepository.findByCountryIdAndCodeIgnoreCase(country.getId(), code)
                .orElseGet(GeoState::new);
        state.setCountry(country);
        state.setCode(code);
        state.setName(name);
        state.setNormalizedName(GeographyNormalizer.normalize(name));
        state.setActive(true);
        state.setSourceRelease(release);
        GeoState saved = stateRepository.save(state);

        GeoStatePoint point = statePointRepository.findByStateId(saved.getId())
                .orElseGet(GeoStatePoint::new);
        point.setState(saved);
        point.setLatitude(latitude);
        point.setLongitude(longitude);
        point.setAlgorithm("DEMO_SEED");
        point.setCrs("EPSG:4326");
        point.setSourceChecksum(release.getChecksumSha256());
        point.setSourceRelease(release);
        point.setLibraryVersion("demo");
        point.setContainmentVerified(false);
        statePointRepository.save(point);

        RegistrantRole[] roles = {
                RegistrantRole.LEARNER,
                RegistrantRole.EXPERT,
                RegistrantRole.PARTNER,
                RegistrantRole.ORGANISATION,
        };
        for (int i = 0; i < roles.length; i++) {
            for (int n = 0; n < roleCounts[i]; n++) {
                seedSyntheticMember(release, saved, roles[i]);
            }
        }
    }

    private void seedSyntheticMember(GeoSourceRelease release, GeoState state, RegistrantRole role) {
        UUID ownerId = UUID.randomUUID();

        MapConsent consent = new MapConsent();
        consent.setOwnerType(role);
        consent.setOwnerId(ownerId);
        consent.grantAggregateConsent(Instant.now(), "demo-synthetic-v1");
        consentRepository.save(consent);

        MemberGeography association = new MemberGeography();
        association.setOwnerType(role);
        association.setOwnerId(ownerId);
        association.setCountry(state.getCountry());
        association.setState(state);
        association.setMatchStatus(GeographyMatchStatus.MATCHED);
        association.setConfidence(1.0);
        association.setMatchSource(GeographyMatchSource.GEOGRAPHIC_REFERENCE);
        association.setSourceRelease(release);
        association.setReviewedBy("demo-seed");
        association.setReviewedAt(Instant.now());
        memberGeographyRepository.save(association);
    }

    private static int[] counts(int learner, int expert, int partner, int organisation) {
        return new int[]{learner, expert, partner, organisation};
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private static String normalize(String value) {
        return GeographyNormalizer.normalize(value);
    }
}
