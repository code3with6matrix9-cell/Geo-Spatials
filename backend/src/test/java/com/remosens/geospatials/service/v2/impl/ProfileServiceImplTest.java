package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.dto.v2.request.LocationRequest;
import com.remosens.geospatials.dto.v2.request.ProfileUpdateRequest;
import com.remosens.geospatials.dto.v2.response.ProfileResponse;
import com.remosens.geospatials.entity.v2.User;
import com.remosens.geospatials.entity.v2.UserProfile;
import com.remosens.geospatials.enums.CollaborationInterest;
import com.remosens.geospatials.enums.ExperienceLevel;
import com.remosens.geospatials.enums.InstitutionType;
import com.remosens.geospatials.enums.LearnerStatus;
import com.remosens.geospatials.enums.LearningGoal;
import com.remosens.geospatials.enums.LearningMode;
import com.remosens.geospatials.enums.OpportunityType;
import com.remosens.geospatials.enums.OrganisationType;
import com.remosens.geospatials.enums.RepresentativeDesignation;
import com.remosens.geospatials.enums.Sector;
import com.remosens.geospatials.enums.TeachingFormat;
import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;
import com.remosens.geospatials.enums.v2.ProfileLocationSource;
import com.remosens.geospatials.enums.v2.PublicMapLocationLevel;
import com.remosens.geospatials.exception.v2.ProfileValidationException;
import com.remosens.geospatials.repository.v2.UserProfileRepository;
import com.remosens.geospatials.security.v2.V2UserPrincipal;
import com.remosens.geospatials.service.v2.ProfileValidator;
import com.remosens.geospatials.service.v2.PublicMapLocationResolver;
import com.remosens.geospatials.service.v2.V2SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileServiceImplTest {

    private static final Instant NOW =
            Instant.parse("2027-01-02T10:15:30Z");

    @Mock
    private V2SessionService sessionService;

    @Mock
    private UserProfileRepository profileRepository;

    @Mock
    private PublicMapLocationResolver publicMapLocationResolver;

    private ProfileServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ProfileServiceImpl(
                sessionService,
                profileRepository,
                new ProfileValidator(),
                publicMapLocationResolver,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void getReturnsIncompleteProfileWhenUserHasNotSavedOne() {
        User user = user(AccountType.LEARNER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        when(profileRepository.findByUserId(user.getId()))
                .thenReturn(Optional.empty());

        ProfileResponse response = service.getMyProfile(authentication(user));

        assertFalse(response.profileCompleted());
        assertEquals(user.getId(), response.userId());
        assertEquals("Person Example", response.fullName());
        assertEquals("person@example.com", response.email());
        assertEquals("+919876543210", response.mobileNumber());
        assertEquals(AccountType.LEARNER, response.accountType());
        assertEquals(Set.of(), response.technologies());
        assertEquals(Set.of(), response.teachingFormats());
        assertEquals(Set.of(), response.sectors());
        assertEquals(Set.of(), response.opportunityTypes());
        assertEquals(Set.of(), response.collaborationInterests());
        assertEquals(null, response.location());
    }

    @Test
    void getReturnsStoredProfileAndAccountTypeFromPersistedUser() {
        User user = user(AccountType.LEARNER);
        UserProfile profile = new UserProfile();
        profile.setId(UUID.randomUUID());
        profile.setUser(user);
        profile.setProfileCompleted(true);
        profile.setConsentToContact(true);
        profile.setNotifyOnLaunch(false);
        profile.setCountry("India");
        profile.setState("Maharashtra");
        profile.setCity("Pune");
        profile.setInstitution("Test Institute");
        profile.setCurrentStatus(LearnerStatus.POSTGRADUATE);
        profile.setExperienceLevel(ExperienceLevel.INTERMEDIATE);
        profile.setLearningMode(LearningMode.HYBRID);
        profile.setLearningGoal(LearningGoal.UPSKILL);
        profile.getTechnologies().add(Technology.GIS);
        profile.setCreatedAt(NOW);
        profile.setUpdatedAt(NOW);
        profile.setCompletedAt(NOW);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        when(profileRepository.findByUserId(user.getId()))
                .thenReturn(Optional.of(profile));

        ProfileResponse response = service.getMyProfile(authentication(user));

        assertTrue(response.profileCompleted());
        assertEquals(AccountType.LEARNER, response.accountType());
        assertEquals("Pune", response.location().city());
        assertEquals(Set.of(Technology.GIS), response.technologies());
        assertTrue(response.consentToContact());
        assertFalse(response.notifyOnLaunch());
        assertEquals("Test Institute", response.institution());
    }

    @Test
    void learnerCreatesCompleteProfileWithAllLearnerFields() {
        User user = user(AccountType.LEARNER);
        stubCreate(user);
        ProfileUpdateRequest request = learnerRequest().build();

        ProfileResponse response = service.upsertMyProfile(
                authentication(user),
                request
        );

        assertTrue(response.profileCompleted());
        assertEquals(NOW, response.completedAt());
        assertEquals(NOW, response.createdAt());
        assertEquals(NOW, response.updatedAt());
        assertEquals(LearnerStatus.WORKING_PROFESSIONAL, response.currentStatus());
        assertEquals("Test College", response.institution());
        assertEquals("Geoinformatics", response.fieldOfStudy());
        assertEquals(ExperienceLevel.ADVANCED, response.experienceLevel());
        assertEquals(LearningMode.ONLINE, response.learningMode());
        assertEquals(LearningGoal.START_CAREER, response.learningGoal());
        assertEquals("Learner description", response.description());
        assertEquals(Set.of(Technology.GIS, Technology.REMOTE_SENSING),
                response.technologies());
        assertEquals("India", response.location().country());
        assertEquals("Maharashtra", response.location().state());
        assertEquals("Pune", response.location().city());
        assertEquals(ProfileLocationSource.MANUAL, response.location().source());
        assertTrue(response.notifyOnLaunch());

        ArgumentCaptor<UserProfile> captor =
                ArgumentCaptor.forClass(UserProfile.class);
        verify(profileRepository).saveAndFlush(captor.capture());
        assertEquals(user, captor.getValue().getUser());
        assertTrue(captor.getValue().isProfileCompleted());
    }

    @Test
    void trainerCreatesCompleteProfileWithOptionalFields() {
        User user = user(AccountType.TRAINER);
        stubCreate(user);
        ProfileUpdateRequest request = ProfileUpdateRequest.builder()
                .consentToContact(true)
                .notifyOnLaunch(false)
                .technologies(Set.of(Technology.DIGITAL_TWINS, Technology.GIS))
                .designation("Senior Trainer")
                .organisation("Geo Org")
                .yearsOfExperience(12)
                .linkedinUrl("https://linkedin.com/in/example")
                .portfolioUrl("https://example.com/portfolio")
                .bio("Trainer bio")
                .teachingFormats(Set.of(TeachingFormat.COURSE, TeachingFormat.WORKSHOP))
                .location(manual("India", "Karnataka", "Bengaluru"))
                .build();

        ProfileResponse response = service.upsertMyProfile(
                authentication(user),
                request
        );

        assertTrue(response.profileCompleted());
        assertEquals(AccountType.TRAINER, response.accountType());
        assertEquals("Senior Trainer", response.designation());
        assertEquals("Geo Org", response.organisation());
        assertEquals(12, response.yearsOfExperience());
        assertEquals("https://linkedin.com/in/example", response.linkedinUrl());
        assertEquals("https://example.com/portfolio", response.portfolioUrl());
        assertEquals("Trainer bio", response.bio());
        assertEquals(Set.of(TeachingFormat.COURSE, TeachingFormat.WORKSHOP),
                response.teachingFormats());
        assertEquals(Set.of(Technology.DIGITAL_TWINS, Technology.GIS),
                response.technologies());
        assertFalse(response.notifyOnLaunch());
    }

    @Test
    void partnerCreatesCompleteProfileWithOptionalFields() {
        User user = user(AccountType.PARTNER);
        stubCreate(user);
        ProfileUpdateRequest request = ProfileUpdateRequest.builder()
                .consentToContact(true)
                .notifyOnLaunch(true)
                .technologies(Set.of(Technology.LIDAR))
                .organisationName("Partner Org")
                .organisationType(OrganisationType.COMPANY)
                .designation("Hiring Manager")
                .website("https://partner.example.com")
                .sectors(Set.of(Sector.URBAN_PLANNING, Sector.INFRASTRUCTURE))
                .opportunityTypes(Set.of(OpportunityType.JOB, OpportunityType.INTERNSHIP))
                .hiringNeeds("Hiring GIS analysts")
                .location(manual("India", null, "Delhi"))
                .build();

        ProfileResponse response = service.upsertMyProfile(
                authentication(user),
                request
        );

        assertTrue(response.profileCompleted());
        assertEquals("Partner Org", response.organisationName());
        assertEquals(OrganisationType.COMPANY, response.organisationType());
        assertEquals("Hiring Manager", response.designation());
        assertEquals("https://partner.example.com", response.website());
        assertEquals(Set.of(Sector.URBAN_PLANNING, Sector.INFRASTRUCTURE),
                response.sectors());
        assertEquals(Set.of(OpportunityType.JOB, OpportunityType.INTERNSHIP),
                response.opportunityTypes());
        assertEquals("Hiring GIS analysts", response.hiringNeeds());
        assertEquals(Set.of(Technology.LIDAR), response.technologies());
    }

    @Test
    void academiaCreatesCompleteProfileWithoutRequiringTechnologies() {
        User user = user(AccountType.ACADEMIA);
        stubCreate(user);
        ProfileUpdateRequest request = ProfileUpdateRequest.builder()
                .consentToContact(true)
                .institutionName("Test University")
                .institutionType(InstitutionType.UNIVERSITY)
                .representativeDesignation(
                        RepresentativeDesignation.DEAN_HOD
                )
                .officialWebsite("https://university.example.com")
                .collaborationInterests(Set.of(
                        CollaborationInterest.INDUSTRIAL_TRAINING,
                        CollaborationInterest.RESEARCH_PROJECT_COLLABORATION
                ))
                .description("Collaboration description")
                .location(manual("India", "Tamil Nadu", "Chennai"))
                .build();

        ProfileResponse response = service.upsertMyProfile(
                authentication(user),
                request
        );

        assertTrue(response.profileCompleted());
        assertEquals("Test University", response.institutionName());
        assertEquals(InstitutionType.UNIVERSITY, response.institutionType());
        assertEquals(RepresentativeDesignation.DEAN_HOD,
                response.representativeDesignation());
        assertEquals("https://university.example.com", response.officialWebsite());
        assertEquals("Collaboration description", response.description());
        assertEquals(Set.of(
                        CollaborationInterest.INDUSTRIAL_TRAINING,
                        CollaborationInterest.RESEARCH_PROJECT_COLLABORATION
                ),
                response.collaborationInterests());
        assertEquals(Set.of(), response.technologies());
        assertEquals("Tamil Nadu", response.location().state());
    }

    @Test
    void learnerRejectsMissingRequiredFields() {
        User user = user(AccountType.LEARNER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        ProfileUpdateRequest request = ProfileUpdateRequest.builder()
                .consentToContact(true)
                .location(manual("India", null, "Pune"))
                .build();

        ProfileValidationException exception = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(authentication(user), request)
        );

        assertTrue(exception.getErrors().containsKey("currentStatus"));
        assertTrue(exception.getErrors().containsKey("institution"));
        assertTrue(exception.getErrors().containsKey("experienceLevel"));
        assertTrue(exception.getErrors().containsKey("learningMode"));
        assertTrue(exception.getErrors().containsKey("learningGoal"));
        assertTrue(exception.getErrors().containsKey("technologies"));
        verify(profileRepository, never()).saveAndFlush(any());
    }

    @Test
    void trainerRejectsMissingTeachingFormatsAndTechnologies() {
        User user = user(AccountType.TRAINER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        ProfileUpdateRequest request = ProfileUpdateRequest.builder()
                .consentToContact(true)
                .location(manual("India", null, "Pune"))
                .build();

        ProfileValidationException exception = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(authentication(user), request)
        );

        assertTrue(exception.getErrors().containsKey("teachingFormats"));
        assertTrue(exception.getErrors().containsKey("technologies"));
    }

    @Test
    void partnerRejectsMissingRequiredFields() {
        User user = user(AccountType.PARTNER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        ProfileUpdateRequest request = ProfileUpdateRequest.builder()
                .consentToContact(true)
                .location(manual("India", null, "Pune"))
                .build();

        ProfileValidationException exception = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(authentication(user), request)
        );

        assertTrue(exception.getErrors().containsKey("organisationName"));
        assertTrue(exception.getErrors().containsKey("organisationType"));
        assertTrue(exception.getErrors().containsKey("technologies"));
        assertTrue(exception.getErrors().containsKey("sectors"));
        assertTrue(exception.getErrors().containsKey("opportunityTypes"));
    }

    @Test
    void academiaRejectsMissingFieldsAndRequiredState() {
        User user = user(AccountType.ACADEMIA);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        ProfileUpdateRequest request = ProfileUpdateRequest.builder()
                .consentToContact(true)
                .location(manual("India", null, "Chennai"))
                .build();

        ProfileValidationException exception = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(authentication(user), request)
        );

        assertTrue(exception.getErrors().containsKey("institutionName"));
        assertTrue(exception.getErrors().containsKey("institutionType"));
        assertTrue(exception.getErrors().containsKey("representativeDesignation"));
        assertTrue(exception.getErrors().containsKey("collaborationInterests"));
        assertTrue(exception.getErrors().containsKey("location.state"));
    }

    @Test
    void rejectsMissingConsent() {
        User user = user(AccountType.TRAINER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        ProfileUpdateRequest request = trainerRequest()
                .consentToContact(false)
                .build();

        ProfileValidationException exception = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(authentication(user), request)
        );

        assertTrue(exception.getErrors().containsKey("consentToContact"));
    }

    @Test
    void rejectsIncompatibleAccountSpecificFields() {
        User learner = user(AccountType.LEARNER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(learner);
        ProfileUpdateRequest learnerWithTrainerField = learnerRequest()
                .teachingFormats(Set.of(TeachingFormat.COURSE))
                .build();

        ProfileValidationException first = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(
                        authentication(learner),
                        learnerWithTrainerField
                )
        );
        assertTrue(first.getErrors().containsKey("teachingFormats"));

        User academia = user(AccountType.ACADEMIA);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(academia);
        ProfileUpdateRequest academiaWithDesignation =
                ProfileUpdateRequest.builder()
                        .consentToContact(true)
                        .institutionName("University")
                        .institutionType(InstitutionType.COLLEGE)
                        .representativeDesignation(
                                RepresentativeDesignation.OTHER
                        )
                        .collaborationInterests(Set.of(
                                CollaborationInterest.INDUSTRIAL_TRAINING
                        ))
                        .designation("Not allowed for academia")
                        .location(manual("India", "State", "City"))
                        .build();

        ProfileValidationException second = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(
                        authentication(academia),
                        academiaWithDesignation
                )
        );
        assertTrue(second.getErrors().containsKey("designation"));
    }

    @Test
    void rejectsIdentityAndAccountTypeInputFields() {
        User user = user(AccountType.LEARNER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        ProfileUpdateRequest request = learnerRequest()
                .userId(UUID.randomUUID())
                .email("other@example.com")
                .accountType(AccountType.PARTNER)
                .build();

        ProfileValidationException exception = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(authentication(user), request)
        );

        assertTrue(exception.getErrors().containsKey("userId"));
        assertTrue(exception.getErrors().containsKey("email"));
        assertTrue(exception.getErrors().containsKey("accountType"));
    }

    @Test
    void repeatedPutUpdatesSameProfileAndUsesFullReplacementSemantics() {
        User user = user(AccountType.TRAINER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);

        UserProfile existing = new UserProfile();
        UUID profileId = UUID.randomUUID();
        existing.setId(profileId);
        existing.setUser(user);
        existing.setCreatedAt(NOW.minusSeconds(3600));
        existing.setUpdatedAt(NOW.minusSeconds(3600));
        existing.setCompletedAt(NOW.minusSeconds(3600));
        existing.setProfileCompleted(true);
        existing.setOrganisation("Old Org");
        existing.setBio("Old bio");
        existing.getTechnologies().add(Technology.GIS);
        when(profileRepository.findByUserIdForUpdate(user.getId()))
                .thenReturn(Optional.of(existing));
        when(profileRepository.saveAndFlush(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ProfileUpdateRequest update = trainerRequest().build();
        ProfileResponse response = service.upsertMyProfile(
                authentication(user),
                update
        );

        assertEquals(existing.getUser().getId(), response.userId());
        assertEquals(NOW.minusSeconds(3600), response.createdAt());
        assertEquals(NOW.minusSeconds(3600), response.completedAt());
        assertEquals(NOW, response.updatedAt());
        assertEquals(null, response.organisation());
        assertEquals(null, response.bio());
        assertEquals(Set.of(Technology.GIS), response.technologies());
        assertTrue(response.profileCompleted());
        verify(profileRepository).saveAndFlush(existing);
        assertEquals(profileId, existing.getId());
    }

    @Test
    void rejectsInvalidUrlsAndOverlongTextValues() {
        User user = user(AccountType.TRAINER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        ProfileUpdateRequest request = trainerRequest()
                .linkedinUrl("linkedin.com/not-http")
                .portfolioUrl("https://example.com/" + "a".repeat(300))
                .bio("b".repeat(601))
                .build();

        ProfileValidationException exception = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(authentication(user), request)
        );

        assertTrue(exception.getErrors().containsKey("linkedinUrl"));
        assertTrue(exception.getErrors().containsKey("portfolioUrl"));
        assertTrue(exception.getErrors().containsKey("bio"));
    }

    @Test
    void rejectsYearsOfExperienceOutsideRange() {
        User user = user(AccountType.TRAINER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        ProfileUpdateRequest request = trainerRequest()
                .yearsOfExperience(61)
                .build();

        ProfileValidationException exception = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(authentication(user), request)
        );

        assertTrue(exception.getErrors().containsKey("yearsOfExperience"));
    }

    @Test
    void acceptsValidBrowserCoordinatesAndMetadata() {
        User user = user(AccountType.LEARNER);
        stubCreate(user);
        Instant capturedAt = Instant.parse("2027-01-02T09:00:00Z");
        LocationRequest location = new LocationRequest(
                "India",
                "Maharashtra",
                "Pune",
                18.520430,
                73.856744,
                12.5,
                capturedAt,
                ProfileLocationSource.BROWSER
        );
        ProfileUpdateRequest request = learnerRequest()
                .location(location)
                .build();

        ProfileResponse response = service.upsertMyProfile(
                authentication(user),
                request
        );

        assertEquals(18.520430, response.location().latitude());
        assertEquals(73.856744, response.location().longitude());
        assertEquals(12.5, response.location().accuracyMetres());
        assertEquals(capturedAt, response.location().capturedAt());
        assertEquals(ProfileLocationSource.BROWSER, response.location().source());
    }

    @Test
    void rejectsInvalidCoordinatesPartialCoordinatesAndNegativeAccuracy() {
        User user = user(AccountType.TRAINER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);

        ProfileUpdateRequest invalidRange = trainerRequest()
                .location(new LocationRequest(
                        "India",
                        null,
                        "Pune",
                        90.1,
                        181.0,
                        -1.0,
                        null,
                        ProfileLocationSource.BROWSER
                ))
                .build();
        ProfileValidationException rangeException = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(
                        authentication(user),
                        invalidRange
                )
        );
        assertTrue(rangeException.getErrors().containsKey("location.latitude"));
        assertTrue(rangeException.getErrors().containsKey("location.longitude"));
        assertTrue(rangeException.getErrors().containsKey("location.accuracyMetres"));

        ProfileUpdateRequest partial = trainerRequest()
                .location(new LocationRequest(
                        "India",
                        null,
                        "Pune",
                        18.5,
                        null,
                        null,
                        null,
                        ProfileLocationSource.MANUAL
                ))
                .build();
        ProfileValidationException partialException = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(
                        authentication(user),
                        partial
                )
        );
        assertTrue(partialException.getErrors().containsKey("location.latitude"));
        assertTrue(partialException.getErrors().containsKey("location.longitude"));
    }

    @Test
    void rejectsNonFiniteCoordinatesAndAccuracy() {
        User user = user(AccountType.TRAINER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        ProfileUpdateRequest request = trainerRequest()
                .location(new LocationRequest(
                        "India",
                        null,
                        "Pune",
                        Double.NaN,
                        Double.POSITIVE_INFINITY,
                        Double.NaN,
                        null,
                        ProfileLocationSource.BROWSER
                ))
                .build();

        ProfileValidationException exception = assertThrows(
                ProfileValidationException.class,
                () -> service.upsertMyProfile(authentication(user), request)
        );
        assertTrue(exception.getErrors().containsKey("location.latitude"));
        assertTrue(exception.getErrors().containsKey("location.longitude"));
        assertTrue(exception.getErrors().containsKey("location.accuracyMetres"));
    }

    @Test
    void defaultsNotifyOnLaunchToTrueWhenOmitted() {
        User user = user(AccountType.LEARNER);
        stubCreate(user);
        ProfileUpdateRequest request = learnerRequest()
                .notifyOnLaunch(null)
                .build();

        ProfileResponse response = service.upsertMyProfile(
                authentication(user),
                request
        );

        assertTrue(response.notifyOnLaunch());
    }

    @Test
    void mapVisibilityDefaultsFalseAndStoresNoPublicCoordinates() {
        User user = user(AccountType.LEARNER);
        stubCreate(user);
        ProfileUpdateRequest request = learnerRequest()
                .mapVisible(null)
                .build();

        ProfileResponse response = service.upsertMyProfile(
                authentication(user),
                request
        );

        assertFalse(response.mapVisible());
        ArgumentCaptor<UserProfile> captor =
                ArgumentCaptor.forClass(UserProfile.class);
        verify(profileRepository).saveAndFlush(captor.capture());
        assertFalse(captor.getValue().isMapVisible());
        assertEquals(null, captor.getValue().getPublicLatitude());
        assertEquals(null, captor.getValue().getPublicLongitude());
        assertEquals(null, captor.getValue().getPublicLocationLevel());
        verify(publicMapLocationResolver, never()).resolve(any(), any());
    }

    @Test
    void mapVisibilityOptInStoresBackendDerivedApproximation() {
        User user = user(AccountType.LEARNER);
        stubCreate(user);
        when(publicMapLocationResolver.resolve("India", "Maharashtra"))
                .thenReturn(new PublicMapLocationResolver.ResolvedPublicLocation(
                        19.75,
                        75.71,
                        PublicMapLocationLevel.STATE
                ));
        ProfileUpdateRequest request = learnerRequest()
                .mapVisible(true)
                .build();

        ProfileResponse response = service.upsertMyProfile(
                authentication(user),
                request
        );

        assertTrue(response.mapVisible());
        ArgumentCaptor<UserProfile> captor =
                ArgumentCaptor.forClass(UserProfile.class);
        verify(profileRepository).saveAndFlush(captor.capture());
        UserProfile saved = captor.getValue();
        assertTrue(saved.isMapVisible());
        assertEquals(19.75, saved.getPublicLatitude());
        assertEquals(75.71, saved.getPublicLongitude());
        assertEquals(PublicMapLocationLevel.STATE, saved.getPublicLocationLevel());
        assertEquals(NOW, saved.getPublicLocationResolvedAt());
        // Private coordinates remain independent and untouched here.
        assertEquals(null, saved.getLatitude());
        assertEquals(null, saved.getLongitude());
    }

    @Test
    void disablingMapVisibilityClearsPreviouslyStoredPublicCoordinates() {
        User user = user(AccountType.TRAINER);
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        UserProfile existing = new UserProfile();
        existing.setId(UUID.randomUUID());
        existing.setUser(user);
        existing.setCreatedAt(NOW.minusSeconds(3600));
        existing.setUpdatedAt(NOW.minusSeconds(3600));
        existing.setProfileCompleted(true);
        existing.setCompletedAt(NOW.minusSeconds(3600));
        existing.setMapVisible(true);
        existing.setPublicLatitude(19.75);
        existing.setPublicLongitude(75.71);
        existing.setPublicLocationLevel(PublicMapLocationLevel.STATE);
        existing.setPublicLocationResolvedAt(NOW.minusSeconds(3600));
        when(profileRepository.findByUserIdForUpdate(user.getId()))
                .thenReturn(Optional.of(existing));
        when(profileRepository.saveAndFlush(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ProfileResponse response = service.upsertMyProfile(
                authentication(user),
                trainerRequest().mapVisible(false).build()
        );

        assertFalse(response.mapVisible());
        assertEquals(null, existing.getPublicLatitude());
        assertEquals(null, existing.getPublicLongitude());
        assertEquals(null, existing.getPublicLocationLevel());
        assertEquals(null, existing.getPublicLocationResolvedAt());
    }

    @Test
    void unresolvedPublicLocationLeavesOptedInProfileWithoutCoordinates() {
        User user = user(AccountType.TRAINER);
        stubCreate(user);
        when(publicMapLocationResolver.resolve("India", null)).thenReturn(null);
        ProfileUpdateRequest request = trainerRequest()
                .mapVisible(true)
                .build();

        service.upsertMyProfile(authentication(user), request);

        ArgumentCaptor<UserProfile> captor =
                ArgumentCaptor.forClass(UserProfile.class);
        verify(profileRepository).saveAndFlush(captor.capture());
        assertTrue(captor.getValue().isMapVisible());
        assertEquals(null, captor.getValue().getPublicLatitude());
        assertEquals(null, captor.getValue().getPublicLongitude());
    }

    private void stubCreate(User user) {
        when(sessionService.resolveVerifiedUser(any())).thenReturn(user);
        when(profileRepository.findByUserIdForUpdate(user.getId()))
                .thenReturn(Optional.empty());
        when(profileRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            UserProfile profile = invocation.getArgument(0);
            if (profile.getId() == null) {
                profile.setId(UUID.randomUUID());
            }
            return profile;
        });
    }

    private static ProfileUpdateRequest.ProfileUpdateRequestBuilder learnerRequest() {
        return ProfileUpdateRequest.builder()
                .consentToContact(true)
                .technologies(Set.of(
                        Technology.GIS,
                        Technology.REMOTE_SENSING
                ))
                .currentStatus(LearnerStatus.WORKING_PROFESSIONAL)
                .institution("Test College")
                .fieldOfStudy("Geoinformatics")
                .experienceLevel(ExperienceLevel.ADVANCED)
                .learningMode(LearningMode.ONLINE)
                .learningGoal(LearningGoal.START_CAREER)
                .description("Learner description")
                .location(manual("India", "Maharashtra", "Pune"));
    }

    private static ProfileUpdateRequest.ProfileUpdateRequestBuilder trainerRequest() {
        return ProfileUpdateRequest.builder()
                .consentToContact(true)
                .technologies(Set.of(Technology.GIS))
                .teachingFormats(Set.of(TeachingFormat.COURSE))
                .location(manual("India", null, "Pune"));
    }

    private static LocationRequest manual(
            String country,
            String state,
            String city
    ) {
        return new LocationRequest(
                country,
                state,
                city,
                null,
                null,
                null,
                null,
                ProfileLocationSource.MANUAL
        );
    }

    private static User user(AccountType accountType) {
        return User.builder()
                .id(UUID.randomUUID())
                .fullName("Person Example")
                .email("person@example.com")
                .passwordHash("hash")
                .mobileNumber("+919876543210")
                .accountType(accountType)
                .emailVerified(true)
                .build();
    }

    private static Authentication authentication(User user) {
        V2UserPrincipal principal = new V2UserPrincipal(
                user.getId(),
                user.getEmail(),
                user.getAccountType()
        );
        return UsernamePasswordAuthenticationToken.authenticated(
                principal,
                null,
                List.of()
        );
    }
}
