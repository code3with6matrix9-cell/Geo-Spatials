package com.remosens.geospatials.service.v2;

import com.remosens.geospatials.entity.GeoCountry;
import com.remosens.geospatials.entity.GeoCountryPoint;
import com.remosens.geospatials.entity.GeoState;
import com.remosens.geospatials.entity.GeoStatePoint;
import com.remosens.geospatials.enums.v2.PublicMapLocationLevel;
import com.remosens.geospatials.repository.GeoCountryPointRepository;
import com.remosens.geospatials.repository.GeoCountryRepository;
import com.remosens.geospatials.repository.GeoStatePointRepository;
import com.remosens.geospatials.repository.GeoStateRepository;
import com.remosens.geospatials.service.GeographyNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Resolves a privacy-safe public map approximation from canonical geography.
 *
 * <p>Coordinates are only taken from validated representative points derived
 * from canonical boundaries ({@code geo_state_points} and
 * {@code geo_country_points}). The user's private captured latitude/longitude
 * is never read by this component. When a state is supplied but cannot be
 * matched unambiguously, no guess is made and the profile stays off the public
 * map. When no state is supplied, a validated country centroid is used if one
 * exists; otherwise the profile stays off the map.</p>
 */
@Component
@RequiredArgsConstructor
public class PublicMapLocationResolver {

    private final GeoCountryRepository countryRepository;
    private final GeoStateRepository stateRepository;
    private final GeoCountryPointRepository countryPointRepository;
    private final GeoStatePointRepository statePointRepository;

    public ResolvedPublicLocation resolve(String countryText, String stateText) {
        GeoCountry country = resolveCountry(countryText);
        if (country == null || !country.isActive()) {
            return null;
        }

        if (hasText(stateText)) {
            GeoState state = resolveState(country, stateText.trim());
            if (state == null || !state.isActive()) {
                return null;
            }
            return statePointRepository.findByStateId(state.getId())
                    .filter(PublicMapLocationResolver::isValidPoint)
                    .map(point -> new ResolvedPublicLocation(
                            point.getLatitude(),
                            point.getLongitude(),
                            PublicMapLocationLevel.STATE
                    ))
                    .orElse(null);
        }

        return countryPointRepository.findByCountryId(country.getId())
                .filter(PublicMapLocationResolver::isValidPoint)
                .map(point -> new ResolvedPublicLocation(
                        point.getLatitude(),
                        point.getLongitude(),
                        PublicMapLocationLevel.COUNTRY
                ))
                .orElse(null);
    }

    public static boolean isValidCoordinate(double latitude, double longitude) {
        return Double.isFinite(latitude)
                && Double.isFinite(longitude)
                && latitude >= -90.0
                && latitude <= 90.0
                && longitude >= -180.0
                && longitude <= 180.0;
    }

    private GeoCountry resolveCountry(String countryText) {
        if (!hasText(countryText)) {
            return null;
        }
        String trimmed = countryText.trim();

        if (trimmed.length() == 2) {
            Optional<GeoCountry> byIso = countryRepository
                    .findByIsoAlpha2IgnoreCase(trimmed);
            if (byIso.isPresent()) {
                return byIso.get();
            }
        }

        String normalized = GeographyNormalizer.normalize(trimmed);
        if (normalized == null) {
            return null;
        }
        return countryRepository.findByNormalizedName(normalized).orElse(null);
    }

    private GeoState resolveState(GeoCountry country, String stateText) {
        String normalized = GeographyNormalizer.normalize(stateText);
        if (normalized != null) {
            Optional<GeoState> byName = stateRepository
                    .findByCountryIdAndNormalizedName(country.getId(), normalized);
            if (byName.isPresent()) {
                return byName.get();
            }
        }

        if (stateText.length() <= 24) {
            return stateRepository
                    .findByCountryIdAndCodeIgnoreCase(country.getId(), stateText)
                    .orElse(null);
        }
        return null;
    }

    private static boolean isValidPoint(GeoStatePoint point) {
        return point != null
                && point.isContainmentVerified()
                && isValidCoordinate(point.getLatitude(), point.getLongitude());
    }

    private static boolean isValidPoint(GeoCountryPoint point) {
        return point != null
                && point.isContainmentVerified()
                && isValidCoordinate(point.getLatitude(), point.getLongitude());
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public record ResolvedPublicLocation(
            double latitude,
            double longitude,
            PublicMapLocationLevel level
    ) {
    }
}
