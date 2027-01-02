package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.dto.v2.request.LocationRequest;
import com.remosens.geospatials.dto.v2.request.ProfileUpdateRequest;
import com.remosens.geospatials.dto.v2.response.LocationResponse;
import com.remosens.geospatials.dto.v2.response.ProfileResponse;
import com.remosens.geospatials.entity.v2.User;
import com.remosens.geospatials.entity.v2.UserProfile;
import com.remosens.geospatials.exception.v2.ProfileValidationException;
import com.remosens.geospatials.repository.v2.UserProfileRepository;
import com.remosens.geospatials.service.v2.ProfileService;
import com.remosens.geospatials.service.v2.ProfileValidator;
import com.remosens.geospatials.service.v2.PublicMapLocationResolver;
import com.remosens.geospatials.service.v2.V2SessionService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Profile completion service.
 *
 * <p>{@code PUT /api/v2/profile/me} uses full-replacement upsert semantics:
 * the first successful request creates the user's single profile, and each
 * later request replaces all profile fields, including optional fields and
 * multi-select collections. The user identity and account type always come
 * from the authenticated server-side principal and persisted V2 user.</p>
 */
@Service
public class ProfileServiceImpl implements ProfileService {

    private final V2SessionService sessionService;
    private final UserProfileRepository profileRepository;
    private final ProfileValidator validator;
    private final PublicMapLocationResolver publicMapLocationResolver;
    private final Clock clock;

    public ProfileServiceImpl(
            V2SessionService sessionService,
            UserProfileRepository profileRepository,
            ProfileValidator validator,
            PublicMapLocationResolver publicMapLocationResolver,
            @Qualifier("verificationClock") Clock clock
    ) {
        this.sessionService = sessionService;
        this.profileRepository = profileRepository;
        this.validator = validator;
        this.publicMapLocationResolver = publicMapLocationResolver;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public ProfileResponse getMyProfile(Authentication authentication) {
        User user = sessionService.resolveVerifiedUser(authentication);
        UserProfile profile = profileRepository
                .findByUserId(user.getId())
                .orElse(null);
        return toResponse(user, profile);
    }

    @Override
    @Transactional
    public ProfileResponse upsertMyProfile(
            Authentication authentication,
            ProfileUpdateRequest request
    ) {
        User user = sessionService.resolveVerifiedUser(authentication);

        Map<String, String> errors = new TreeMap<>();
        validator.validate(user.getAccountType(), request, errors);
        if (!errors.isEmpty()) {
            throw new ProfileValidationException(errors);
        }

        Instant now = clock.instant();
        UserProfile profile = profileRepository
                .findByUserIdForUpdate(user.getId())
                .orElseGet(() -> {
                    UserProfile created = new UserProfile();
                    created.setUser(user);
                    created.setCreatedAt(now);
                    return created;
                });

        applyRequest(profile, request, now);
        if (!profile.isProfileCompleted() || profile.getCompletedAt() == null) {
            profile.setCompletedAt(now);
        }
        profile.setProfileCompleted(true);
        if (profile.getCreatedAt() == null) {
            profile.setCreatedAt(now);
        }
        profile.setUpdatedAt(now);

        UserProfile saved = profileRepository.saveAndFlush(profile);
        return toResponse(user, saved);
    }

    private void applyRequest(
            UserProfile profile,
            ProfileUpdateRequest request,
            Instant now
    ) {
        LocationRequest location = request.location();

        profile.setConsentToContact(Boolean.TRUE.equals(request.consentToContact()));
        profile.setNotifyOnLaunch(
                request.notifyOnLaunch() == null
                        ? true
                        : request.notifyOnLaunch()
        );
        profile.setMapVisible(Boolean.TRUE.equals(request.mapVisible()));

        profile.setCountry(clean(location.country()));
        profile.setState(clean(location.state()));
        profile.setCity(clean(location.city()));
        profile.setLatitude(location.latitude());
        profile.setLongitude(location.longitude());
        profile.setLocationAccuracyMetres(location.accuracyMetres());
        profile.setLocationCapturedAt(location.capturedAt());
        profile.setLocationSource(location.source());

        profile.setCurrentStatus(request.currentStatus());
        profile.setInstitution(clean(request.institution()));
        profile.setFieldOfStudy(clean(request.fieldOfStudy()));
        profile.setExperienceLevel(request.experienceLevel());
        profile.setLearningMode(request.learningMode());
        profile.setLearningGoal(request.learningGoal());

        profile.setDesignation(clean(request.designation()));
        profile.setOrganisation(clean(request.organisation()));
        profile.setYearsOfExperience(request.yearsOfExperience());
        profile.setLinkedinUrl(clean(request.linkedinUrl()));
        profile.setPortfolioUrl(clean(request.portfolioUrl()));
        profile.setBio(clean(request.bio()));

        profile.setOrganisationName(clean(request.organisationName()));
        profile.setOrganisationType(request.organisationType());
        profile.setWebsite(clean(request.website()));
        profile.setHiringNeeds(clean(request.hiringNeeds()));

        profile.setInstitutionName(clean(request.institutionName()));
        profile.setInstitutionType(request.institutionType());
        profile.setOfficialWebsite(clean(request.officialWebsite()));
        profile.setRepresentativeDesignation(request.representativeDesignation());
        profile.setDescription(clean(request.description()));

        replaceSet(profile.getTechnologies(), request.technologies());
        replaceSet(profile.getTeachingFormats(), request.teachingFormats());
        replaceSet(profile.getSectors(), request.sectors());
        replaceSet(profile.getOpportunityTypes(), request.opportunityTypes());
        replaceSet(
                profile.getCollaborationInterests(),
                request.collaborationInterests()
        );

        updatePublicMapLocation(profile, now);
    }

    /**
     * Public map coordinates are derived exclusively from validated canonical
     * geography. They are recomputed on every profile save, and cleared when
     * visibility is disabled or no valid approximation exists.
     */
    private void updatePublicMapLocation(
            UserProfile profile,
            Instant now
    ) {
        if (!profile.isMapVisible()) {
            clearPublicMapLocation(profile);
            return;
        }

        PublicMapLocationResolver.ResolvedPublicLocation resolved =
                publicMapLocationResolver.resolve(
                        profile.getCountry(),
                        profile.getState()
                );
        if (resolved == null
                || !PublicMapLocationResolver.isValidCoordinate(
                        resolved.latitude(),
                        resolved.longitude()
                )) {
            clearPublicMapLocation(profile);
            return;
        }

        profile.setPublicLatitude(resolved.latitude());
        profile.setPublicLongitude(resolved.longitude());
        profile.setPublicLocationLevel(resolved.level());
        profile.setPublicLocationResolvedAt(now);
    }

    private static void clearPublicMapLocation(UserProfile profile) {
        profile.setPublicLatitude(null);
        profile.setPublicLongitude(null);
        profile.setPublicLocationLevel(null);
        profile.setPublicLocationResolvedAt(null);
    }

    private static String clean(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static <T> void replaceSet(
            Set<T> target,
            Set<T> source
    ) {
        target.clear();
        if (source != null) {
            target.addAll(source);
        }
    }

    private ProfileResponse toResponse(
            User user,
            UserProfile profile
    ) {
        if (profile == null) {
            return ProfileResponse.builder()
                    .userId(user.getId())
                    .fullName(user.getFullName())
                    .email(user.getEmail())
                    .mobileNumber(user.getMobileNumber())
                    .accountType(user.getAccountType())
                    .profileCompleted(false)
                    .mapVisible(false)
                    .technologies(Set.of())
                    .teachingFormats(Set.of())
                    .sectors(Set.of())
                    .opportunityTypes(Set.of())
                    .collaborationInterests(Set.of())
                    .build();
        }

        boolean hasLocation = profile.getCountry() != null
                || profile.getState() != null
                || profile.getCity() != null
                || profile.getLatitude() != null
                || profile.getLongitude() != null
                || profile.getLocationAccuracyMetres() != null
                || profile.getLocationCapturedAt() != null
                || profile.getLocationSource() != null;

        LocationResponse location = hasLocation
                ? new LocationResponse(
                        profile.getCountry(),
                        profile.getState(),
                        profile.getCity(),
                        profile.getLatitude(),
                        profile.getLongitude(),
                        profile.getLocationAccuracyMetres(),
                        profile.getLocationCapturedAt(),
                        profile.getLocationSource()
                )
                : null;

        return ProfileResponse.builder()
                .userId(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .mobileNumber(user.getMobileNumber())
                .accountType(user.getAccountType())
                .profileCompleted(profile.isProfileCompleted())
                .completedAt(profile.getCompletedAt())
                .createdAt(profile.getCreatedAt())
                .updatedAt(profile.getUpdatedAt())
                .consentToContact(profile.isConsentToContact())
                .notifyOnLaunch(profile.isNotifyOnLaunch())
                .mapVisible(profile.isMapVisible())
                .technologies(copy(profile.getTechnologies()))
                .location(location)
                .currentStatus(profile.getCurrentStatus())
                .institution(profile.getInstitution())
                .fieldOfStudy(profile.getFieldOfStudy())
                .experienceLevel(profile.getExperienceLevel())
                .learningMode(profile.getLearningMode())
                .learningGoal(profile.getLearningGoal())
                .designation(profile.getDesignation())
                .organisation(profile.getOrganisation())
                .yearsOfExperience(profile.getYearsOfExperience())
                .linkedinUrl(profile.getLinkedinUrl())
                .portfolioUrl(profile.getPortfolioUrl())
                .bio(profile.getBio())
                .teachingFormats(copy(profile.getTeachingFormats()))
                .organisationName(profile.getOrganisationName())
                .organisationType(profile.getOrganisationType())
                .website(profile.getWebsite())
                .sectors(copy(profile.getSectors()))
                .opportunityTypes(copy(profile.getOpportunityTypes()))
                .hiringNeeds(profile.getHiringNeeds())
                .institutionName(profile.getInstitutionName())
                .institutionType(profile.getInstitutionType())
                .officialWebsite(profile.getOfficialWebsite())
                .representativeDesignation(profile.getRepresentativeDesignation())
                .collaborationInterests(copy(profile.getCollaborationInterests()))
                .description(profile.getDescription())
                .build();
    }

    private static <T extends Comparable<T>> Set<T> copy(Set<T> source) {
        return source == null ? Set.of() : new TreeSet<>(source);
    }
}
