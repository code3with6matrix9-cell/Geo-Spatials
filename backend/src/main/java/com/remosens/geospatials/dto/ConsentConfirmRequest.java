package com.remosens.geospatials.dto;

import jakarta.validation.constraints.NotBlank;

public record ConsentConfirmRequest(
        @NotBlank String token,
        boolean policyAccepted
) {
}
