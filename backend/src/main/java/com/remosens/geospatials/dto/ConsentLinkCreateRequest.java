package com.remosens.geospatials.dto;

import com.remosens.geospatials.enums.ConsentAction;
import com.remosens.geospatials.enums.RegistrantRole;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ConsentLinkCreateRequest(
        @NotNull RegistrantRole ownerType,
        @NotNull UUID ownerId,
        @NotNull ConsentAction action,
        @NotBlank String policyVersion,
        @Min(5) @Max(30) Integer expiresInMinutes
) {
}
