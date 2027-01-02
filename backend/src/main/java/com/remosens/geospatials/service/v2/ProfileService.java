package com.remosens.geospatials.service.v2;

import com.remosens.geospatials.dto.v2.request.ProfileUpdateRequest;
import com.remosens.geospatials.dto.v2.response.ProfileResponse;
import org.springframework.security.core.Authentication;

public interface ProfileService {

    ProfileResponse getMyProfile(Authentication authentication);

    ProfileResponse upsertMyProfile(
            Authentication authentication,
            ProfileUpdateRequest request
    );
}
