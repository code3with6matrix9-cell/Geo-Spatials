package com.remosens.geospatials.dto;

import com.remosens.geospatials.enums.ConsentScope;
import jakarta.validation.constraints.NotNull;

public record ConsentRevokeRequest(
        @NotNull ConsentScope scope,
        String reason,
        String policyVersion
) {
}
