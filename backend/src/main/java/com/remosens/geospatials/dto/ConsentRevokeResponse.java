package com.remosens.geospatials.dto;

import com.remosens.geospatials.enums.ConsentScope;
import com.remosens.geospatials.enums.RegistrantRole;

import java.time.Instant;
import java.util.UUID;

public record ConsentRevokeResponse(
        RegistrantRole ownerType,
        UUID ownerId,
        ConsentScope scope,
        boolean aggregateConsent,
        Instant revokedAt
) {
}
