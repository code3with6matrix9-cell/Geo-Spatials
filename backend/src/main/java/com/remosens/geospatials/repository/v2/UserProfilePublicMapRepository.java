package com.remosens.geospatials.repository.v2;

import com.remosens.geospatials.entity.v2.UserProfile;
import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Dynamic, bounded public-map profile search. Optional filters are only added
 * to the query when supplied so nullable values are never bound into SQL
 * functions and all user input remains a typed bound parameter.
 */
public interface UserProfilePublicMapRepository {

    Page<UserProfile> findEligibleMapUsers(
            AccountType accountType,
            String country,
            String state,
            String city,
            Technology technology,
            String search,
            Pageable pageable
    );
}
