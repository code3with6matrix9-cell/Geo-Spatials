package com.remosens.geospatials.repository;

import java.util.UUID;

/**
 * Projection for the privacy-safe aggregate query. Column aliases in
 * {@link MemberGeographyRepository#aggregateEligibleCounts()} are quoted so the
 * PostgreSQL driver preserves this camelCase shape.
 */
public interface AggregateCountRow {

    UUID getCountryId();

    String getCountryIso2();

    String getCountryName();

    UUID getStateId();

    String getStateCode();

    String getStateName();

    String getRole();

    long getTotal();
}
