package com.remosens.geospatials.service.v2;

import com.remosens.geospatials.dto.v2.response.PublicMapFiltersResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapUserResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapUsersResponse;

import java.util.UUID;

public interface PublicMapService {

    PublicMapUsersResponse getUsers(PublicMapQuery query);

    PublicMapFiltersResponse getFilters();

    PublicMapUserResponse getUser(UUID publicId);
}
