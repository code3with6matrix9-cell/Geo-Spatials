package com.remosens.geospatials.dto;

import com.remosens.geospatials.enums.LocationType;
import com.remosens.geospatials.enums.LocationVerificationStatus;
import jakarta.validation.constraints.NotNull;

public record LocationVerificationRequest(
        @NotNull LocationVerificationStatus verificationStatus,
        String canonicalCountryId,
        String canonicalStateId,
        String canonicalPlaceId,
        LocationType locationType,
        String reason
) {
}
