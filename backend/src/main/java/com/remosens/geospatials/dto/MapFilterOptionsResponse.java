package com.remosens.geospatials.dto;

import java.time.Instant;
import java.util.List;

public record MapFilterOptionsResponse(
        String snapshotId,
        Instant snapshotAt,
        List<MapGeoRef> countries,
        List<MapGeoRef> states
) {
}
