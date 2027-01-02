package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.dto.v2.response.PublicMapFiltersResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapUserResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapUsersResponse;
import com.remosens.geospatials.entity.v2.User;
import com.remosens.geospatials.entity.v2.UserProfile;
import com.remosens.geospatials.enums.RepresentativeDesignation;
import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;
import com.remosens.geospatials.exception.v2.ResourceNotFoundException;
import com.remosens.geospatials.repository.v2.PublicMapCityRow;
import com.remosens.geospatials.repository.v2.PublicMapStateRow;
import com.remosens.geospatials.repository.v2.UserProfileRepository;
import com.remosens.geospatials.service.v2.PublicMapQuery;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicMapServiceImplTest {

    @Mock
    private UserProfileRepository profileRepository;

    @InjectMocks
    private PublicMapServiceImpl service;

    @Test
    void mapsEligiblePageAndPassesCombinedFiltersToRepository() {
        UUID publicId = UUID.randomUUID();
        UserProfile profile = eligibleProfile(
                AccountType.TRAINER,
                publicId,
                "Pune"
        );
        profile.setDesignation("Senior Trainer");
        profile.setOrganisation("Geo Org");
        profile.setBio("Trainer bio");
        profile.getTechnologies().add(Technology.REMOTE_SENSING);
        profile.getTechnologies().add(Technology.GIS);
        PageRequest pageRequest = PageRequest.of(1, 20);
        when(profileRepository.findEligibleMapUsers(
                eq(AccountType.TRAINER),
                eq("India"),
                eq("Maharashtra"),
                eq("Pune"),
                eq(Technology.GIS),
                eq("geo"),
                any(Pageable.class)
        )).thenReturn(new PageImpl<>(List.of(profile), pageRequest, 41));

        PublicMapUsersResponse response = service.getUsers(PublicMapQuery.from(
                "TRAINER", "India", "Maharashtra", "Pune", "GIS", "geo",
                "1", "20"
        ));

        assertEquals(1, response.users().size());
        assertEquals(1, response.page());
        assertEquals(20, response.size());
        assertEquals(41, response.totalElements());
        assertEquals(3, response.totalPages());
        assertTrue(response.hasMore());

        PublicMapUserResponse user = response.users().getFirst();
        assertEquals(publicId.toString(), user.publicId());
        assertEquals("Person Example", user.displayName());
        assertEquals(AccountType.TRAINER, user.accountType());
        assertEquals(19.75, user.approximateLatitude());
        assertEquals(75.71, user.approximateLongitude());
        assertEquals("Senior Trainer", user.designation());
        assertEquals("Geo Org", user.organisationName());
        assertEquals("Trainer bio", user.description());
        assertEquals(
                List.of(Technology.GIS, Technology.REMOTE_SENSING),
                user.technologies()
        );

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(profileRepository).findEligibleMapUsers(
                eq(AccountType.TRAINER),
                eq("India"),
                eq("Maharashtra"),
                eq("Pune"),
                eq(Technology.GIS),
                eq("geo"),
                captor.capture()
        );
        assertEquals(1, captor.getValue().getPageNumber());
        assertEquals(20, captor.getValue().getPageSize());
    }

    @Test
    void publicDtoContainsNoPrivateIdentityOrExactLocationFields() throws Exception {
        UserProfile profile = eligibleProfile(
                AccountType.LEARNER,
                UUID.randomUUID(),
                "Pune"
        );
        profile.setInstitution("Test College");
        profile.setDescription("Public learner description");
        profile.setLatitude(18.520430);
        profile.setLongitude(73.856744);
        profile.setLocationAccuracyMetres(5.0);
        profile.getTechnologies().add(Technology.GIS);
        PageRequest pageRequest = PageRequest.of(0, 20);
        when(profileRepository.findEligibleMapUsers(
                any(), any(), any(), any(), any(), any(), any(Pageable.class)
        )).thenReturn(new PageImpl<>(List.of(profile), pageRequest, 1));

        PublicMapUsersResponse response = service.getUsers(PublicMapQuery.from(
                null, null, null, null, null, null, null, null
        ));

        PublicMapUserResponse user = response.users().getFirst();
        assertEquals("Test College", user.organisationName());
        assertEquals("Public learner description", user.description());
        assertEquals(19.75, user.approximateLatitude());
        assertEquals(75.71, user.approximateLongitude());

        String json = new ObjectMapper().writeValueAsString(response);
        assertFalse(json.contains("\"email\""));
        assertFalse(json.contains("\"mobileNumber\""));
        assertFalse(json.contains("\"passwordHash\""));
        assertFalse(json.contains("\"userId\""));
        assertFalse(json.contains("\"id\""));
        assertFalse(json.contains("\"consentToContact\""));
        assertFalse(json.contains("\"notifyOnLaunch\""));
        assertFalse(json.contains("\"latitude\""));
        assertFalse(json.contains("\"longitude\""));
        assertFalse(json.contains("18.52043"));
        assertFalse(json.contains("73.856744"));
        assertTrue(json.contains("\"publicId\""));
        assertTrue(json.contains("\"approximateLatitude\""));
    }

    @Test
    void mapsAccountSpecificPublicFieldsWithoutLeakingPartnerHiringNeeds() {
        UserProfile partner = eligibleProfile(
                AccountType.PARTNER,
                UUID.randomUUID(),
                "Delhi"
        );
        partner.setOrganisationName("Partner Org");
        partner.setDesignation("Hiring Manager");
        partner.setHiringNeeds("Private hiring note");
        partner.setWebsite("https://partner.example.com");
        partner.getTechnologies().add(Technology.LIDAR);

        UserProfile academia = eligibleProfile(
                AccountType.ACADEMIA,
                UUID.randomUUID(),
                "Chennai"
        );
        academia.setState("Tamil Nadu");
        academia.setInstitutionName("Test University");
        academia.setRepresentativeDesignation(RepresentativeDesignation.DEAN_HOD);
        academia.setDescription("Collaboration description");
        academia.setOfficialWebsite("https://university.example.com");

        when(profileRepository.findEligibleMapUsers(
                any(), any(), any(), any(), any(), any(), any(Pageable.class)
        )).thenReturn(new PageImpl<>(
                List.of(partner, academia),
                PageRequest.of(0, 20),
                2
        ));

        PublicMapUsersResponse response = service.getUsers(PublicMapQuery.from(
                null, null, null, null, null, null, null, null
        ));

        PublicMapUserResponse partnerDto = response.users().get(0);
        assertEquals("Partner Org", partnerDto.organisationName());
        assertEquals("Hiring Manager", partnerDto.designation());
        assertEquals(null, partnerDto.description());
        assertEquals(List.of(Technology.LIDAR), partnerDto.technologies());

        PublicMapUserResponse academiaDto = response.users().get(1);
        assertEquals("Test University", academiaDto.organisationName());
        assertEquals("DEAN_HOD", academiaDto.designation());
        assertEquals("Collaboration description", academiaDto.description());
        assertEquals(List.of(), academiaDto.technologies());
    }

    @Test
    void defensivelyOmitsIneligibleProfilesReturnedByRepository() {
        UserProfile hidden = eligibleProfile(
                AccountType.LEARNER,
                UUID.randomUUID(),
                "Pune"
        );
        hidden.setMapVisible(false);
        UserProfile unverifiedProfile = eligibleProfile(
                AccountType.LEARNER,
                UUID.randomUUID(),
                "Pune"
        );
        unverifiedProfile.getUser().setEmailVerified(false);
        UserProfile noCoordinates = eligibleProfile(
                AccountType.LEARNER,
                UUID.randomUUID(),
                "Pune"
        );
        noCoordinates.setPublicLatitude(null);
        noCoordinates.setPublicLongitude(null);
        when(profileRepository.findEligibleMapUsers(
                any(), any(), any(), any(), any(), any(), any(Pageable.class)
        )).thenReturn(new PageImpl<>(
                List.of(hidden, unverifiedProfile, noCoordinates),
                PageRequest.of(0, 20),
                3
        ));

        PublicMapUsersResponse response = service.getUsers(PublicMapQuery.from(
                null, null, null, null, null, null, null, null
        ));

        assertTrue(response.users().isEmpty());
    }

    @Test
    void filtersAreMappedFromEligibleRows() {
        when(profileRepository.findEligibleMapAccountTypes())
                .thenReturn(List.of(AccountType.LEARNER, AccountType.TRAINER));
        when(profileRepository.findEligibleMapCountries())
                .thenReturn(List.of("India"));
        when(profileRepository.findEligibleMapStates())
                .thenReturn(List.of(new PublicMapStateRow("India", "Maharashtra")));
        when(profileRepository.findEligibleMapCities())
                .thenReturn(List.of(new PublicMapCityRow(
                        "India", "Maharashtra", "Pune")));
        when(profileRepository.findEligibleMapTechnologies())
                .thenReturn(List.of(Technology.GIS));

        PublicMapFiltersResponse filters = service.getFilters();

        assertEquals(
                List.of(AccountType.LEARNER, AccountType.TRAINER),
                filters.accountTypes()
        );
        assertEquals(List.of("India"), filters.countries());
        assertEquals(
                List.of(new PublicMapFiltersResponse.StateOption(
                        "India", "Maharashtra")),
                filters.states()
        );
        assertEquals(
                List.of(new PublicMapFiltersResponse.CityOption(
                        "India", "Maharashtra", "Pune")),
                filters.cities()
        );
        assertEquals(List.of(Technology.GIS), filters.technologies());
    }

    @Test
    void publicUserLookupUsesOpaqueIdAndReturnsNotFoundForHiddenOrUnknown() {
        UUID publicId = UUID.randomUUID();
        UserProfile profile = eligibleProfile(AccountType.LEARNER, publicId, "Pune");
        when(profileRepository.findEligibleMapUserByPublicId(publicId))
                .thenReturn(Optional.of(profile));

        PublicMapUserResponse response = service.getUser(publicId);

        assertEquals(publicId.toString(), response.publicId());

        UUID missing = UUID.randomUUID();
        when(profileRepository.findEligibleMapUserByPublicId(missing))
                .thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getUser(missing));
    }

    private static UserProfile eligibleProfile(
            AccountType accountType,
            UUID publicId,
            String city
    ) {
        User user = User.builder()
                .id(UUID.randomUUID())
                .fullName("Person Example")
                .email("person@example.com")
                .passwordHash("secret-hash")
                .mobileNumber("+919876543210")
                .accountType(accountType)
                .emailVerified(true)
                .build();
        UserProfile profile = new UserProfile();
        profile.setId(UUID.randomUUID());
        profile.setUser(user);
        profile.setPublicId(publicId);
        profile.setProfileCompleted(true);
        profile.setMapVisible(true);
        profile.setConsentToContact(true);
        profile.setNotifyOnLaunch(true);
        profile.setCountry("India");
        profile.setState("Maharashtra");
        profile.setCity(city);
        profile.setPublicLatitude(19.75);
        profile.setPublicLongitude(75.71);
        return profile;
    }
}
