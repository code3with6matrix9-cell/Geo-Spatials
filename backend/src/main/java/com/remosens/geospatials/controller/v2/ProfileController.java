package com.remosens.geospatials.controller.v2;

import com.remosens.geospatials.dto.v2.request.ProfileUpdateRequest;
import com.remosens.geospatials.dto.v2.response.ProfileResponse;
import com.remosens.geospatials.response.ApiResponse;
import com.remosens.geospatials.response.ApiResponseBuilder;
import com.remosens.geospatials.service.v2.ProfileService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Authenticated V2 profile-completion endpoints.
 *
 * <p>Both endpoints resolve ownership exclusively from the server-side
 * authenticated V2 session principal. No user id or account type is trusted
 * from the request body.</p>
 */
@RestController
@RequestMapping("/api/v2/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<ProfileResponse>> getMyProfile(
            Authentication authentication
    ) {
        ProfileResponse profile = profileService.getMyProfile(authentication);
        return ResponseEntity.ok(
                ApiResponseBuilder.success(
                        "Profile retrieved successfully",
                        profile
                )
        );
    }

    @PutMapping("/me")
    public ResponseEntity<ApiResponse<ProfileResponse>> upsertMyProfile(
            @Valid @RequestBody ProfileUpdateRequest request,
            Authentication authentication
    ) {
        ProfileResponse profile =
                profileService.upsertMyProfile(authentication, request);
        return ResponseEntity.ok(
                ApiResponseBuilder.success(
                        "Profile saved successfully",
                        profile
                )
        );
    }

    @RequestMapping(
            path = "/me",
            method = {
                    RequestMethod.POST,
                    RequestMethod.PATCH,
                    RequestMethod.DELETE,
                    RequestMethod.HEAD
            }
    )
    public ResponseEntity<ApiResponse<Void>> rejectUnsupportedMethod(
            HttpServletRequest request
    ) throws HttpRequestMethodNotSupportedException {
        throw new HttpRequestMethodNotSupportedException(
                request.getMethod(),
                List.of("GET", "PUT")
        );
    }
}
