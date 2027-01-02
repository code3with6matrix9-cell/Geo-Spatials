package com.remosens.geospatials.repository.v2;

/**
 * Projection for map filter state options derived from eligible profiles.
 */
public record PublicMapStateRow(
        String country,
        String state
) {
    public String name() {
        return state;
    }
}
