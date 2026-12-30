package com.remosens.geospatials.dto;

import com.remosens.geospatials.enums.RegistrantRole;

import java.time.Instant;

public record RegistrationResponse(
        RegistrantRole role,
        Instant registeredAt,
        String message
) {
}
