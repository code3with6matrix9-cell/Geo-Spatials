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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicMapLocationResolverTest {

    @Mock
    private GeoCountryRepository countryRepository;

    @Mock
    private GeoStateRepository stateRepository;

    @Mock
    private GeoCountryPointRepository countryPointRepository;

    @Mock
    private GeoStatePointRepository statePointRepository;

    private PublicMapLocationResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new PublicMapLocationResolver(
                countryRepository,
                stateRepository,
                countryPointRepository,
                statePointRepository
        );
    }

    @Test
    void resolvesVerifiedStateRepresentativePoint() {
        GeoCountry country = country("India", "IN");
        GeoState state = state("Maharashtra", "MH");
        GeoStatePoint point = statePoint(19.75, 75.71, true);
        when(countryRepository.findByNormalizedName("india"))
                .thenReturn(Optional.of(country));
        when(stateRepository.findByCountryIdAndNormalizedName(
                country.getId(), "maharashtra"))
                .thenReturn(Optional.of(state));
        when(statePointRepository.findByStateId(state.getId()))
                .thenReturn(Optional.of(point));

        PublicMapLocationResolver.ResolvedPublicLocation resolved =
                resolver.resolve("  India ", " Maharashtra ");

        assertEquals(19.75, resolved.latitude());
        assertEquals(75.71, resolved.longitude());
        assertEquals(PublicMapLocationLevel.STATE, resolved.level());
        verify(countryPointRepository, never()).findByCountryId(country.getId());
    }

    @Test
    void resolvesCountryByIsoCodeAndFallsBackToVerifiedCountryPoint() {
        GeoCountry country = country("India", "IN");
        GeoCountryPoint point = countryPoint(22.35, 78.66, true);
        when(countryRepository.findByIsoAlpha2IgnoreCase("in"))
                .thenReturn(Optional.of(country));
        when(countryPointRepository.findByCountryId(country.getId()))
                .thenReturn(Optional.of(point));

        PublicMapLocationResolver.ResolvedPublicLocation resolved =
                resolver.resolve("in", "   ");

        assertEquals(22.35, resolved.latitude());
        assertEquals(78.66, resolved.longitude());
        assertEquals(PublicMapLocationLevel.COUNTRY, resolved.level());
    }

    @Test
    void resolvesStateByCodeWhenNormalizedNameDoesNotMatch() {
        GeoCountry country = country("India", "IN");
        GeoState state = state("Maharashtra", "MH");
        when(countryRepository.findByNormalizedName("india"))
                .thenReturn(Optional.of(country));
        when(stateRepository.findByCountryIdAndNormalizedName(
                country.getId(), "mh"))
                .thenReturn(Optional.empty());
        when(stateRepository.findByCountryIdAndCodeIgnoreCase(
                country.getId(), "MH"))
                .thenReturn(Optional.of(state));
        when(statePointRepository.findByStateId(state.getId()))
                .thenReturn(Optional.of(statePoint(19.75, 75.71, true)));

        PublicMapLocationResolver.ResolvedPublicLocation resolved =
                resolver.resolve("India", "MH");

        assertEquals(PublicMapLocationLevel.STATE, resolved.level());
    }

    @Test
    void unmatchedSuppliedStateIsHiddenAndDoesNotGuessCountryCentroid() {
        GeoCountry country = country("India", "IN");
        when(countryRepository.findByNormalizedName("india"))
                .thenReturn(Optional.of(country));
        when(stateRepository.findByCountryIdAndNormalizedName(
                country.getId(), "unknown state"))
                .thenReturn(Optional.empty());
        when(stateRepository.findByCountryIdAndCodeIgnoreCase(
                country.getId(), "Unknown State"))
                .thenReturn(Optional.empty());

        assertNull(resolver.resolve("India", "Unknown State"));
        verify(countryPointRepository, never()).findByCountryId(country.getId());
    }

    @Test
    void unverifiedOrOutOfRangePointIsRejected() {
        GeoCountry country = country("India", "IN");
        GeoState state = state("Maharashtra", "MH");
        when(countryRepository.findByNormalizedName("india"))
                .thenReturn(Optional.of(country));
        when(stateRepository.findByCountryIdAndNormalizedName(
                country.getId(), "maharashtra"))
                .thenReturn(Optional.of(state));
        when(statePointRepository.findByStateId(state.getId()))
                .thenReturn(Optional.of(statePoint(19.75, 75.71, false)));

        assertNull(resolver.resolve("India", "Maharashtra"));

        when(statePointRepository.findByStateId(state.getId()))
                .thenReturn(Optional.of(statePoint(Double.NaN, 75.71, true)));
        assertNull(resolver.resolve("India", "Maharashtra"));
    }

    @Test
    void missingOrInactiveCountryAndInactiveStateAreHidden() {
        assertNull(resolver.resolve(" ", "Maharashtra"));
        assertNull(resolver.resolve(null, null));
        verify(countryRepository, never()).findByNormalizedName(anyString());

        GeoCountry inactiveCountry = country("India", "IN");
        inactiveCountry.setActive(false);
        when(countryRepository.findByNormalizedName("india"))
                .thenReturn(Optional.of(inactiveCountry));
        assertNull(resolver.resolve("India", "Maharashtra"));

        GeoCountry country = country("India", "IN");
        GeoState inactiveState = state("Maharashtra", "MH");
        inactiveState.setActive(false);
        when(countryRepository.findByNormalizedName("india"))
                .thenReturn(Optional.of(country));
        when(stateRepository.findByCountryIdAndNormalizedName(
                country.getId(), "maharashtra"))
                .thenReturn(Optional.of(inactiveState));
        assertNull(resolver.resolve("India", "Maharashtra"));
    }

    private static GeoCountry country(String name, String iso2) {
        GeoCountry country = new GeoCountry();
        country.setId(UUID.randomUUID());
        country.setName(name);
        country.setIsoAlpha2(iso2);
        country.setNormalizedName(name.toLowerCase());
        country.setActive(true);
        return country;
    }

    private static GeoState state(String name, String code) {
        GeoState state = new GeoState();
        state.setId(UUID.randomUUID());
        state.setName(name);
        state.setCode(code);
        state.setNormalizedName(name.toLowerCase());
        state.setActive(true);
        return state;
    }

    private static GeoStatePoint statePoint(
            double latitude,
            double longitude,
            boolean verified
    ) {
        GeoStatePoint point = new GeoStatePoint();
        point.setId(UUID.randomUUID());
        point.setLatitude(latitude);
        point.setLongitude(longitude);
        point.setContainmentVerified(verified);
        return point;
    }

    private static GeoCountryPoint countryPoint(
            double latitude,
            double longitude,
            boolean verified
    ) {
        GeoCountryPoint point = new GeoCountryPoint();
        point.setId(UUID.randomUUID());
        point.setLatitude(latitude);
        point.setLongitude(longitude);
        point.setContainmentVerified(verified);
        return point;
    }
}
