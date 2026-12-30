package com.remosens.geospatials.dto;

import com.remosens.geospatials.enums.LocationType;
import com.remosens.geospatials.enums.LocationVerificationStatus;
import com.remosens.geospatials.enums.RegistrantRole;

import java.time.Instant;
import java.util.UUID;

public record LocationVerificationResponse(
        RegistrantRole ownerType,
        UUID ownerId,
        LocationVerificationStatus verificationStatus,
        String canonicalCountryId,
        String canonicalStateId,
        String canonicalPlaceId,
        LocationType locationType,
        Instant verifiedAt,
        boolean aggregateConsentGranted
) {
}
