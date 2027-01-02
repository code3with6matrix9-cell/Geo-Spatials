package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.dto.v2.response.PublicMapFiltersResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapUserResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapUsersResponse;
import com.remosens.geospatials.entity.v2.User;
import com.remosens.geospatials.entity.v2.UserProfile;
import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;
import com.remosens.geospatials.exception.v2.ResourceNotFoundException;
import com.remosens.geospatials.repository.v2.PublicMapCityRow;
import com.remosens.geospatials.repository.v2.PublicMapStateRow;
import com.remosens.geospatials.repository.v2.UserProfileRepository;
import com.remosens.geospatials.service.v2.PublicMapLocationResolver;
import com.remosens.geospatials.service.v2.PublicMapQuery;
import com.remosens.geospatials.service.v2.PublicMapService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Privacy-safe public discovery map service. All eligibility rules live in the
 * repository queries; this service maps persisted V2 profiles into a dedicated
 * public DTO that cannot leak private profile/auth fields.
 */
@Service
@RequiredArgsConstructor
public class PublicMapServiceImpl implements PublicMapService {

    private final UserProfileRepository profileRepository;

    @Override
    @Transactional(readOnly = true)
    public PublicMapUsersResponse getUsers(PublicMapQuery query) {
        Page<UserProfile> page = profileRepository.findEligibleMapUsers(
                query.accountType(),
                query.country(),
                query.state(),
                query.city(),
                query.technology(),
                query.search(),
                PageRequest.of(query.page(), query.size())
        );

        List<PublicMapUserResponse> users = page.getContent().stream()
                .map(PublicMapServiceImpl::toPublicUser)
                .flatMap(Optional::stream)
                .toList();

        return new PublicMapUsersResponse(
                users,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.hasNext()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PublicMapFiltersResponse getFilters() {
        List<AccountType> accountTypes =
                profileRepository.findEligibleMapAccountTypes();
        List<String> countries =
                profileRepository.findEligibleMapCountries();
        List<PublicMapFiltersResponse.StateOption> states =
                profileRepository.findEligibleMapStates().stream()
                        .map(PublicMapServiceImpl::toStateOption)
                        .toList();
        List<PublicMapFiltersResponse.CityOption> cities =
                profileRepository.findEligibleMapCities().stream()
                        .map(PublicMapServiceImpl::toCityOption)
                        .toList();
        List<Technology> technologies =
                profileRepository.findEligibleMapTechnologies();

        return new PublicMapFiltersResponse(
                accountTypes,
                countries,
                states,
                cities,
                technologies
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PublicMapUserResponse getUser(UUID publicId) {
        if (publicId == null) {
            throw new ResourceNotFoundException("Map user not found");
        }
        UserProfile profile = profileRepository
                .findEligibleMapUserByPublicId(publicId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Map user not found"
                ));
        return toPublicUser(profile)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Map user not found"
                ));
    }

    private static Optional<PublicMapUserResponse> toPublicUser(
            UserProfile profile
    ) {
        if (profile == null
                || profile.getUser() == null
                || profile.getPublicId() == null
                || profile.getPublicLatitude() == null
                || profile.getPublicLongitude() == null) {
            return Optional.empty();
        }

        double latitude = profile.getPublicLatitude();
        double longitude = profile.getPublicLongitude();
        if (!PublicMapLocationResolver.isValidCoordinate(latitude, longitude)) {
            return Optional.empty();
        }

        User user = profile.getUser();
        AccountType accountType = user.getAccountType();
        if (accountType == null || !user.isEmailVerified()
                || !profile.isProfileCompleted()
                || !profile.isMapVisible()) {
            return Optional.empty();
        }

        return Optional.of(new PublicMapUserResponse(
                profile.getPublicId().toString(),
                user.getFullName(),
                accountType,
                latitude,
                longitude,
                profile.getCountry(),
                profile.getState(),
                profile.getCity(),
                publicDesignation(profile, accountType),
                publicOrganisationName(profile, accountType),
                publicDescription(profile, accountType),
                sortedTechnologies(profile.getTechnologies())
        ));
    }

    private static String publicDesignation(
            UserProfile profile,
            AccountType accountType
    ) {
        return switch (accountType) {
            case TRAINER, PARTNER -> profile.getDesignation();
            case ACADEMIA -> profile.getRepresentativeDesignation() == null
                    ? null
                    : profile.getRepresentativeDesignation().name();
            case LEARNER -> null;
        };
    }

    private static String publicOrganisationName(
            UserProfile profile,
            AccountType accountType
    ) {
        return switch (accountType) {
            case LEARNER -> profile.getInstitution();
            case TRAINER -> profile.getOrganisation();
            case PARTNER -> profile.getOrganisationName();
            case ACADEMIA -> profile.getInstitutionName();
        };
    }

    private static String publicDescription(
            UserProfile profile,
            AccountType accountType
    ) {
        return switch (accountType) {
            case LEARNER, ACADEMIA -> profile.getDescription();
            case TRAINER -> profile.getBio();
            // PARTNER has no designated public-description field; never map
            // arbitrary fields such as hiring needs/URLs into public output.
            case PARTNER -> null;
        };
    }

    private static List<Technology> sortedTechnologies(
            Set<Technology> technologies
    ) {
        if (technologies == null || technologies.isEmpty()) {
            return List.of();
        }
        return technologies.stream()
                .sorted(Comparator.naturalOrder())
                .toList();
    }

    private static PublicMapFiltersResponse.StateOption toStateOption(
            PublicMapStateRow row
    ) {
        return new PublicMapFiltersResponse.StateOption(
                row.country(),
                row.state()
        );
    }

    private static PublicMapFiltersResponse.CityOption toCityOption(
            PublicMapCityRow row
    ) {
        return new PublicMapFiltersResponse.CityOption(
                row.country(),
                row.state(),
                row.city()
        );
    }
}
