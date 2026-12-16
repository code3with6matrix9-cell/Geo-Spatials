package com.remosens.geospatials.dto;

import com.remosens.geospatials.enums.ConsentAction;
import com.remosens.geospatials.enums.ConsentScope;
import com.remosens.geospatials.enums.RegistrantRole;

import java.time.Instant;
import java.util.UUID;

/**
 * The production email path returns {@code token = null} because the raw token goes only
 * to the configured email provider. The token is non-null only when the explicitly
 * enabled, non-production manual-delivery mode is active. The raw token is never stored
 * in plaintext and never logged.
 */
public record ConsentLinkCreateResponse(
        UUID tokenRecordId,
        RegistrantRole ownerType,
        UUID ownerId,
        ConsentAction action,
        ConsentScope scope,
        Instant expiresAt,
        String token,
        String deliveryStatus
) {
}
