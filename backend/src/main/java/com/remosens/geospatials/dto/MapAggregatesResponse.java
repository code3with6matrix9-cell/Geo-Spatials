package com.remosens.geospatials.dto;

import java.time.Instant;
import java.util.List;

public record MapAggregatesResponse(
        String snapshotId,
        Instant snapshotAt,
        String level,
        MapFilters filters,
        List<MapGroup> groups,
        MapSuppression suppression
) {
}
