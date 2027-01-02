package com.remosens.geospatials.controller.v2;

import com.remosens.geospatials.dto.v2.response.PublicMapFiltersResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapUserResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapUsersResponse;
import com.remosens.geospatials.response.ApiResponse;
import com.remosens.geospatials.response.ApiResponseBuilder;
import com.remosens.geospatials.service.v2.PublicMapQuery;
import com.remosens.geospatials.service.v2.PublicMapService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Public read-only V2 map discovery endpoints. Only explicitly opted-in,
 * verified V2 profiles with a valid backend-derived approximation are returned.
 */
@RestController
@RequestMapping("/api/v2/map")
@RequiredArgsConstructor
public class V2PublicMapController {

    private final PublicMapService publicMapService;

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<PublicMapUsersResponse>> getUsers(
            @RequestParam(required = false) String accountType,
            @RequestParam(required = false) String country,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String technology,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size
    ) {
        PublicMapQuery query = PublicMapQuery.from(
                accountType,
                country,
                state,
                city,
                technology,
                search,
                page,
                size
        );
        PublicMapUsersResponse users = publicMapService.getUsers(query);
        return ResponseEntity.ok(
                ApiResponseBuilder.success(
                        "Map users retrieved successfully",
                        users
                )
        );
    }

    @GetMapping("/filters")
    public ResponseEntity<ApiResponse<PublicMapFiltersResponse>> getFilters() {
        PublicMapFiltersResponse filters = publicMapService.getFilters();
        return ResponseEntity.ok(
                ApiResponseBuilder.success(
                        "Map filters retrieved successfully",
                        filters
                )
        );
    }

    @GetMapping("/users/{publicId}")
    public ResponseEntity<ApiResponse<PublicMapUserResponse>> getUser(
            @PathVariable UUID publicId
    ) {
        PublicMapUserResponse user = publicMapService.getUser(publicId);
        return ResponseEntity.ok(
                ApiResponseBuilder.success(
                        "Map user retrieved successfully",
                        user
                )
        );
    }
}
