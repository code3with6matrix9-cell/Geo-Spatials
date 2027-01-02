package com.remosens.geospatials.dto.v2.response;

import com.remosens.geospatials.enums.v2.ProfileLocationSource;

import java.time.Instant;

public record LocationResponse(
        String country,
        String state,
        String city,
        Double latitude,
        Double longitude,
        Double accuracyMetres,
        Instant capturedAt,
        ProfileLocationSource source
) {
}
