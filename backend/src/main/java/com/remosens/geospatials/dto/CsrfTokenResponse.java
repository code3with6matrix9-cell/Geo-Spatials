package com.remosens.geospatials.dto;

/** The CSRF token and the header/parameter names the browser must use. */
public record CsrfTokenResponse(
        String headerName,
        String parameterName,
        String token
) {
}
