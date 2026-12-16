package com.remosens.geospatials.dto;

/** Public geography reference. {@code id} is a natural key, never an internal UUID. */
public record MapGeoRef(String id, String name) {
}
