package com.remosens.geospatials.dto.v2.request;

import com.remosens.geospatials.enums.v2.ProfileLocationSource;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * Location section of a V2 profile update. Descriptive fields are required;
 * coordinates and accuracy are optional because a user can complete their
 * profile with manually entered country/state/city values.
 */
public record LocationRequest(
        @NotBlank(message = "Country is required")
        @Size(max = 80, message = "Country cannot exceed 80 characters")
        String country,

        @Size(max = 80, message = "State cannot exceed 80 characters")
        String state,

        @NotBlank(message = "City is required")
        @Size(max = 80, message = "City cannot exceed 80 characters")
        String city,

        Double latitude,

        Double longitude,

        Double accuracyMetres,

        Instant capturedAt,

        @NotNull(message = "Location source is required")
        ProfileLocationSource source
) {

    @Override
    public String toString() {
        return "LocationRequest[country=" + country
                + ", state=" + state
                + ", city=" + city
                + ", latitude=" + latitude
                + ", longitude=" + longitude
                + ", accuracyMetres=" + accuracyMetres
                + ", capturedAt=" + capturedAt
                + ", source=" + source + "]";
    }
}
