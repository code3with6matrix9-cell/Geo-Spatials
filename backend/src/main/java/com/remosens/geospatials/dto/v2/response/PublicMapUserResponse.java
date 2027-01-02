package com.remosens.geospatials.dto.v2.response;

import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;

import java.util.List;

/**
 * Privacy-safe public discovery card for an opted-in V2 profile.
 *
 * <p>This record intentionally contains only approved public fields. It never
 * includes email, mobile number, private exact coordinates, addresses,
 * sessions, consent flags, URLs, or internal user/profile identifiers.</p>
 */
public record PublicMapUserResponse(
        String publicId,
        String displayName,
        AccountType accountType,
        double approximateLatitude,
        double approximateLongitude,
        String country,
        String state,
        String city,
        String designation,
        String organisationName,
        String description,
        List<Technology> technologies
) {
}
