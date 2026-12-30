package com.remosens.geospatials.dto.v2.response;

import com.remosens.geospatials.enums.v2.AccountType;

import java.time.Instant;
import java.util.UUID;

public record RegistrationResponse(

        UUID userId,

        String fullName,

        String email,

        String mobileNumber,

        AccountType accountType,

        boolean emailVerified,

        Instant createdAt
) {
}