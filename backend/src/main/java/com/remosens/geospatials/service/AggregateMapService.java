package com.remosens.geospatials.service;

import com.remosens.geospatials.dto.MapAggregatesResponse;
import com.remosens.geospatials.dto.MapFilterOptionsResponse;
import com.remosens.geospatials.dto.MapFilters;
import com.remosens.geospatials.dto.MapGeoRef;
import com.remosens.geospatials.dto.MapGroup;
import com.remosens.geospatials.dto.MapSuppression;
import com.remosens.geospatials.entity.GeoCountry;
import com.remosens.geospatials.entity.GeoCountryPoint;
import com.remosens.geospatials.entity.GeoState;
import com.remosens.geospatials.entity.GeoStatePoint;
import com.remosens.geospatials.repository.AggregateCountRow;
import com.remosens.geospatials.repository.GeoCountryPointRepository;
import com.remosens.geospatials.repository.GeoCountryRepository;
import com.remosens.geospatials.repository.GeoStatePointRepository;
import com.remosens.geospatials.repository.MemberGeographyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Builds the public aggregate responses.
 *
 * <p>Exact counts never leave this service. The privacy service converts them to
 * bands first; this service only attaches canonical representative points and public
 * natural-key labels.</p>
 */
@Service
@RequiredArgsConstructor
public class AggregateMapService {

    private final MemberGeographyRepository memberGeographyRepository;
    private final GeoCountryRepository countryRepository;
    private final GeoCountryPointRepository countryPointRepository;
    private final GeoStatePointRepository statePointRepository;
    private final AggregatePrivacyService privacyService;
    private final AggregateCacheService cacheService;

    @Transactional(readOnly = true)
    public MapAggregatesResponse aggregates(
            String country,
            String state,
            String role,
            String level) {

        String key = "aggregates|" + normalize(country) + "|" + normalize(state)
                + "|" + normalize(role) + "|" + normalize(level);
        return cacheService.get(key, () -> buildAggregates(country, state, role, level));
    }

    @Transactional(readOnly = true)
    public MapFilterOptionsResponse filterOptions(String country) {
        String key = "filters|" + normalize(country);
        return cacheService.get(key, () -> buildFilterOptions(country));
    }

    public void invalidate() {
        cacheService.invalidate();
    }

    private MapAggregatesResponse buildAggregates(
            String country,
            String state,
            String role,
            String level) {

        List<AggregateCountRow> rows = memberGeographyRepository.aggregateEligibleCounts();
        AggregatePrivacyService.PrivacyResult privacy =
                privacyService.suppress(rows, country, state, role, level);

        Map<String, PointView> countryPoints = loadCountryPoints();
        Map<String, PointView> statePoints = loadStatePoints();

        List<MapGroup> groups = new ArrayList<>();
        for (AggregatePrivacyService.PrivacyBucket bucket : privacy.buckets()) {
            PointView point = bucket.stateCode() == null
                    ? countryPoints.get(uppercase(bucket.countryCode()))
                    : statePoints.get(stateKey(bucket.countryCode(), bucket.stateCode()));
            if (point == null && bucket.stateCode() != null) {
                point = countryPoints.get(uppercase(bucket.countryCode()));
            }
            if (point == null) {
                // Without a canonical representative point the bucket cannot be placed
                // on the map. Suppress rather than invent coordinates.
                continue;
            }

            MapGeoRef countryRef = new MapGeoRef(bucket.countryCode(), bucket.countryName());
            MapGeoRef stateRef = bucket.stateCode() == null
                    ? null
                    : new MapGeoRef(bucket.stateCode(), bucket.stateName());

            groups.add(new MapGroup(
                    countryRef,
                    stateRef,
                    point.latitude(),
                    point.longitude(),
                    bucket.countBand(),
                    bucket.categories()));
        }

        String resolvedLevel = level != null && !level.isBlank()
                ? level.trim().toUpperCase(Locale.ROOT)
                : (country != null && !country.isBlank()
                        ? AggregatePrivacyService.LEVEL_STATE
                        : AggregatePrivacyService.LEVEL_COUNTRY);

        return new MapAggregatesResponse(
                UUID.randomUUID().toString(),
                Instant.now(),
                resolvedLevel,
                new MapFilters(country, state, uppercaseOrNull(role)),
                groups,
                new MapSuppression(privacy.belowThreshold(), privacy.fallbackApplied()));
    }

    private MapFilterOptionsResponse buildFilterOptions(String country) {
        List<MapGeoRef> countries = new ArrayList<>();
        for (GeoCountryPoint point : countryPointRepository.findAll()) {
            GeoCountry canonical = point.getCountry();
            if (canonical != null && canonical.isActive()) {
                countries.add(new MapGeoRef(canonical.getIsoAlpha2(), canonical.getName()));
            }
        }
        countries.sort(Comparator.comparing(MapGeoRef::name, String.CASE_INSENSITIVE_ORDER));

        List<MapGeoRef> states = new ArrayList<>();
        GeoCountry selected = resolveCountry(country);
        if (selected != null) {
            for (GeoStatePoint point : statePointRepository.findAll()) {
                GeoState canonical = point.getState();
                if (canonical == null || !canonical.isActive() || canonical.getCountry() == null) {
                    continue;
                }
                if (canonical.getCountry().getId().equals(selected.getId())) {
                    states.add(new MapGeoRef(canonical.getCode(), canonical.getName()));
                }
            }
            states.sort(Comparator.comparing(MapGeoRef::name, String.CASE_INSENSITIVE_ORDER));
        }

        return new MapFilterOptionsResponse(
                UUID.randomUUID().toString(),
                Instant.now(),
                countries,
                states);
    }

    private Map<String, PointView> loadCountryPoints() {
        Map<String, PointView> points = new HashMap<>();
        for (GeoCountryPoint point : countryPointRepository.findAll()) {
            GeoCountry country = point.getCountry();
            if (country != null) {
                points.put(uppercase(country.getIsoAlpha2()),
                        new PointView(point.getLatitude(), point.getLongitude()));
            }
        }
        return points;
    }

    private Map<String, PointView> loadStatePoints() {
        Map<String, PointView> points = new HashMap<>();
        for (GeoStatePoint point : statePointRepository.findAll()) {
            GeoState state = point.getState();
            if (state != null && state.getCountry() != null) {
                points.put(stateKey(state.getCountry().getIsoAlpha2(), state.getCode()),
                        new PointView(point.getLatitude(), point.getLongitude()));
            }
        }
        return points;
    }

    private GeoCountry resolveCountry(String country) {
        if (country == null || country.isBlank()) {
            return null;
        }
        return countryRepository.findByIsoAlpha2IgnoreCase(country.trim())
                .or(() -> countryRepository.findByActiveTrueOrderByNameAsc().stream()
                        .filter(candidate -> candidate.getName().equalsIgnoreCase(country.trim()))
                        .findFirst())
                .orElse(null);
    }

    private static String stateKey(String countryCode, String stateCode) {
        return uppercase(countryCode) + ":" + uppercase(stateCode);
    }

    private static String uppercase(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String uppercaseOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private record PointView(double latitude, double longitude) {
    }
}
