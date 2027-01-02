package com.remosens.geospatials.dto.v2.response;

import java.util.List;

/**
 * Bounded, paginated public map discovery response.
 */
public record PublicMapUsersResponse(
        List<PublicMapUserResponse> users,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasMore
) {
}
