package com.remosens.geospatials.dto;

import com.remosens.geospatials.enums.ConsentAction;
import com.remosens.geospatials.enums.ConsentScope;

import java.time.Instant;

public record ConsentConfirmResponse(
        ConsentScope scope,
        ConsentAction action,
        boolean consent,
        Instant confirmedAt
) {
}
