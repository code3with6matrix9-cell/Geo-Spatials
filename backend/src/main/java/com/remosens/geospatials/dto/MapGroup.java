package com.remosens.geospatials.dto;

import java.util.List;

/**
 * A privacy-safe aggregate group. Coordinates are canonical representative points,
 * never member coordinates.
 */
public record MapGroup(
        MapGeoRef country,
        MapGeoRef state,
        Double latitude,
        Double longitude,
        String countBand,
        List<MapCategory> categories
) {
}
