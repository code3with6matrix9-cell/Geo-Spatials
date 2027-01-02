package com.remosens.geospatials.repository.v2;

/**
 * Projection for map filter city options derived from eligible profiles.
 */
public record PublicMapCityRow(
        String country,
        String state,
        String city
) {
    public String name() {
        return city;
    }
}
