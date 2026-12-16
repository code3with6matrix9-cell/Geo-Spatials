package com.remosens.geospatials.dto;

/** Echo of the applied public filters. Values are natural keys, never internal UUIDs. */
public record MapFilters(String country, String state, String role) {
}
