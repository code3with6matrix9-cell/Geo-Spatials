package com.remosens.geospatials.entity;

import com.remosens.geospatials.enums.LocationType;
import com.remosens.geospatials.enums.LocationVisibility;
import com.remosens.geospatials.enums.RegistrantRole;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UserLocationTest {

    @Test
    void privateVisibilityIsTheDefault() {
        UserLocation location = new UserLocation();

        assertEquals(LocationVisibility.PRIVATE, location.getVisibility());
        assertFalse(location.isVisibilityConsent());
    }

    @Test
    void publicVisibilityRequiresExplicitProfessionalOwnerAndLocation() {
        UserLocation location = visibleApproximateLocation(LocationVisibility.PUBLIC);
        location.setOwnerType(RegistrantRole.LEARNER);
        location.setLocationType(LocationType.CITY);

        assertThrows(IllegalStateException.class, location::enforceVisibilityDefaults);
    }

    @Test
    void consentRevocationImmediatelyRemovesPublicCoordinates() {
        UserLocation location = visibleApproximateLocation(LocationVisibility.APPROXIMATE);

        location.revokeVisibilityConsent();

        assertEquals(LocationVisibility.PRIVATE, location.getVisibility());
        assertFalse(location.isVisibilityConsent());
        assertNull(location.getVisibilityConsentAt());
        assertNull(location.getPublicLatitude());
        assertNull(location.getPublicLongitude());
    }

    @Test
    void rejectsInvalidPrivateCoordinateRanges() {
        UserLocation location = new UserLocation();
        location.setLatitude(91.0);
        location.setLongitude(77.0);

        assertThrows(IllegalArgumentException.class, location::enforceVisibilityDefaults);
    }

    @Test
    void rejectsInvalidPublicCoordinateRanges() {
        UserLocation location = visibleApproximateLocation(LocationVisibility.APPROXIMATE);
        location.setPublicLongitude(181.0);

        assertThrows(IllegalArgumentException.class, location::enforceVisibilityDefaults);
    }

    @Test
    void rejectsUnpairedPrivateCoordinates() {
        UserLocation location = new UserLocation();
        location.setLatitude(28.0);

        assertThrows(IllegalStateException.class, location::enforceVisibilityDefaults);
    }

    @Test
    void rejectsUnpairedPublicCoordinates() {
        UserLocation location = visibleApproximateLocation(LocationVisibility.APPROXIMATE);
        location.setPublicLongitude(null);

        assertThrows(IllegalStateException.class, location::enforceVisibilityDefaults);
    }

    @Test
    void rejectsApproximateVisibilityWithoutConsent() {
        UserLocation location = visibleApproximateLocation(LocationVisibility.APPROXIMATE);
        location.setVisibilityConsent(false);

        assertThrows(IllegalStateException.class, location::enforceVisibilityDefaults);
    }

    @Test
    void rejectsApproximateVisibilityWithoutConsentTimestamp() {
        UserLocation location = visibleApproximateLocation(LocationVisibility.APPROXIMATE);
        location.setVisibilityConsentAt(null);

        assertThrows(IllegalStateException.class, location::enforceVisibilityDefaults);
    }

    @Test
    void rejectsApproximateVisibilityWithoutPublicCoordinates() {
        UserLocation location = visibleApproximateLocation(LocationVisibility.APPROXIMATE);
        location.setPublicLatitude(null);
        location.setPublicLongitude(null);

        assertThrows(IllegalStateException.class, location::enforceVisibilityDefaults);
    }

    @Test
    void rejectsPublicCoordinatesCopiedFromPrivateCoordinates() {
        UserLocation location = visibleApproximateLocation(LocationVisibility.APPROXIMATE);
        location.setLatitude(28.6692);
        location.setLongitude(77.4538);

        assertThrows(IllegalStateException.class, location::enforceVisibilityDefaults);
    }

    @Test
    void acceptsPublicPartnerOfficeLocation() {
        UserLocation location = visibleApproximateLocation(LocationVisibility.PUBLIC);

        location.enforceVisibilityDefaults();

        assertEquals(LocationVisibility.PUBLIC, location.getVisibility());
    }

    @Test
    void acceptsPublicOrganisationOfficeLocation() {
        UserLocation location = visibleApproximateLocation(LocationVisibility.PUBLIC);
        location.setOwnerType(RegistrantRole.ORGANISATION);

        location.enforceVisibilityDefaults();

        assertEquals(LocationVisibility.PUBLIC, location.getVisibility());
    }

    @Test
    void rejectsPublicExpertLocation() {
        UserLocation location = visibleApproximateLocation(LocationVisibility.PUBLIC);
        location.setOwnerType(RegistrantRole.EXPERT);
        location.setLocationType(LocationType.CITY);

        assertThrows(IllegalStateException.class, location::enforceVisibilityDefaults);
    }

    private static UserLocation visibleApproximateLocation(LocationVisibility visibility) {
        UserLocation location = new UserLocation();
        location.setOwnerType(RegistrantRole.PARTNER);
        location.setOwnerId(UUID.randomUUID());
        location.setCountry("India");
        location.setCity("Ghaziabad");
        location.setLocationType(LocationType.OFFICE);
        location.setVisibility(visibility);
        location.setVisibilityConsent(true);
        location.setVisibilityConsentAt(Instant.now());
        location.setPublicLatitude(28.6692);
        location.setPublicLongitude(77.4538);
        return location;
    }
}
