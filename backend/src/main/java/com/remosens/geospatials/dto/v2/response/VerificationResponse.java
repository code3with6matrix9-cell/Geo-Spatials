package com.remosens.geospatials.dto.v2.response;

public record VerificationResponse(
        String email,
        boolean emailVerified
) {
}
