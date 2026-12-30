package com.remosens.geospatials.dto;

import java.util.List;

public record AdminSessionResponse(
        String username,
        List<String> roles,
        CsrfTokenResponse csrf
) {
    public AdminSessionResponse {
        roles = roles == null ? List.of() : List.copyOf(roles);
    }
}
