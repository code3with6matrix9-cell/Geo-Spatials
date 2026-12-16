package com.remosens.geospatials.entity;

import com.remosens.geospatials.enums.LocationVisibility;
import com.remosens.geospatials.enums.RegistrantRole;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapConsentTest {

    @Test
    void aggregateConsentDefaultsToFalse() {
        MapConsent consent = new MapConsent();

        assertFalse(consent.isAggregateConsent());
        assertNull(consent.getAggregateConsentGrantedAt());
        assertNull(consent.getAggregateConsentRevokedAt());
        assertNull(consent.getPolicyVersion());
    }

    @Test
    void grantIsIndependentOfUserLocationVisibility() {
        MapConsent consent = consentOwner();
        UserLocation location = new UserLocation();
        location.setVisibility(LocationVisibility.PRIVATE);

        consent.grantAggregateConsent(Instant.parse("2026-12-15T00:00:00Z"), "hybrid-map-aggregate-v1");
        consent.validateConsentState();

        assertTrue(consent.isAggregateConsent());
        assertFalse(location.isVisibilityConsent());
        assertEquals(LocationVisibility.PRIVATE, location.getVisibility());
    }

    @Test
    void revokeClearsActiveConsent() {
        MapConsent consent = consentOwner();
        consent.grantAggregateConsent(Instant.parse("2026-12-15T00:00:00Z"), "hybrid-map-aggregate-v1");

        consent.revokeAggregateConsent(Instant.parse("2026-12-15T01:00:00Z"));
        consent.validateConsentState();

        assertFalse(consent.isAggregateConsent());
        assertTrue(consent.getAggregateConsentRevokedAt() != null);
    }

    @Test
    void activeConsentRequiresGrantAndPolicyVersion() {
        MapConsent consent = consentOwner();
        consent.setAggregateConsent(true);

        assertThrows(IllegalStateException.class, consent::validateConsentState);
    }

    @Test
    void existingRegistrationCannotBeOptedInByConstruction() {
        MapConsent consent = consentOwner();

        assertFalse(consent.isAggregateConsent());
        assertThrows(IllegalStateException.class,
                () -> consent.revokeAggregateConsent(Instant.parse("2026-12-15T01:00:00Z")));
    }

    private static MapConsent consentOwner() {
        MapConsent consent = new MapConsent();
        consent.setOwnerType(RegistrantRole.LEARNER);
        consent.setOwnerId(UUID.randomUUID());
        return consent;
    }
}
