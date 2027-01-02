package com.remosens.geospatials.dto.v2.response;

import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;

import java.util.List;

/**
 * Filter values derived only from profiles that are currently eligible to
 * appear on the public map. No hidden or unverified profile contributes.
 */
public record PublicMapFiltersResponse(
        List<AccountType> accountTypes,
        List<String> countries,
        List<StateOption> states,
        List<CityOption> cities,
        List<Technology> technologies
) {

    public record StateOption(
            String country,
            String name
    ) {
    }

    public record CityOption(
            String country,
            String state,
            String name
    ) {
    }
}
