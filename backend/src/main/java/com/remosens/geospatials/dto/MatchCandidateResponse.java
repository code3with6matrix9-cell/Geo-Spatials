package com.remosens.geospatials.dto;

import java.util.UUID;

public record MatchCandidateResponse(
        UUID id,
        String ownerType,
        UUID ownerId,
        String country,
        String state,
        String place,
        Double confidence,
        String status,
        String sourceText
) {
}
