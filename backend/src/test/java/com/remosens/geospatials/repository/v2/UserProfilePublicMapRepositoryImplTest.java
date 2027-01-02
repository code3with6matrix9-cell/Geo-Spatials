package com.remosens.geospatials.repository.v2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.remosens.geospatials.entity.v2.User;
import com.remosens.geospatials.entity.v2.UserProfile;
import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Set;

/**
 * Unit tests for {@link UserProfilePublicMapRepositoryImpl}
 * to verify that the search predicate only includes fields approved
 * for public discovery per {@link AccountType}.
 */
@ExtendWith(MockitoExtension.class)
class UserProfilePublicMapRepositoryImplTest {

    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private UserProfilePublicMapRepositoryImpl repository;

    private UserProfile trainerProfile;
    private UserProfile learnerProfile;
    private UserProfile partnerProfile;
    private UserProfile academiaProfile;
    private final ArgumentCaptor<String> countQueryCaptor = ArgumentCaptor.forClass(String.class);

    @BeforeEach
    void setUp() {
        // ---- Trainer profile ----
        User trainerUser = User.builder()
                .id(java.util.UUID.randomUUID())
                .fullName("Dr. Alice Trainer")
                .email("trainer@example.com")
                .accountType(AccountType.TRAINER)
                .emailVerified(true)
                .build();
        trainerProfile = new UserProfile();
        trainerProfile.setId(java.util.UUID.randomUUID());
        trainerProfile.setUser(trainerUser);
        trainerProfile.setPublicId(java.util.UUID.randomUUID());
        trainerProfile.setMapVisible(true);
        trainerProfile.setProfileCompleted(true);
        trainerProfile.setPublicLatitude(19.75);
        trainerProfile.setPublicLongitude(75.71);
        trainerProfile.setTechnologies(Set.of(Technology.GIS));
        trainerProfile.setOrganisation("Geo Learning Solutions");
        trainerProfile.setDesignation("Senior Trainer");

        // ---- Learner profile ----
        User learnerUser = User.builder()
                .id(java.util.UUID.randomUUID())
                .fullName("Bob Learner")
                .email("learner@example.com")
                .accountType(AccountType.LEARNER)
                .emailVerified(true)
                .build();
        learnerProfile = new UserProfile();
        learnerProfile.setId(java.util.UUID.randomUUID());
        learnerProfile.setUser(learnerUser);
        learnerProfile.setPublicId(java.util.UUID.randomUUID());
        learnerProfile.setMapVisible(true);
        learnerProfile.setProfileCompleted(true);
        learnerProfile.setPublicLatitude(18.5);
        learnerProfile.setPublicLongitude(73.8);
        learnerProfile.setInstitution("University of Example");
        learnerProfile.setDescription("Public learner description");
        learnerProfile.setTechnologies(Set.of(Technology.REMOTE_SENSING));

        // ---- Partner profile ----
        User partnerUser = User.builder()
                .id(java.util.UUID.randomUUID())
                .fullName("Partner Person")
                .email("partner@example.com")
                .accountType(AccountType.PARTNER)
                .emailVerified(true)
                .build();
        partnerProfile = new UserProfile();
        partnerProfile.setId(java.util.UUID.randomUUID());
        partnerProfile.setUser(partnerUser);
        partnerProfile.setPublicId(java.util.UUID.randomUUID());
        partnerProfile.setMapVisible(true);
        partnerProfile.setProfileCompleted(true);
        partnerProfile.setPublicLatitude(20.1);
        partnerProfile.setPublicLongitude(77.2);
        partnerProfile.setOrganisationName("Partner Org");
        partnerProfile.setDesignation("Hiring Manager");
        partnerProfile.setTechnologies(Set.of(Technology.LIDAR));

        // ---- Academia profile ----
        User academiaUser = User.builder()
                .id(java.util.UUID.randomUUID())
                .fullName("Prof. Chandra")
                .email("academia@example.com")
                .accountType(AccountType.ACADEMIA)
                .emailVerified(true)
                .build();
        academiaProfile = new UserProfile();
        academiaProfile.setId(java.util.UUID.randomUUID());
        academiaProfile.setUser(academiaUser);
        academiaProfile.setPublicId(java.util.UUID.randomUUID());
        academiaProfile.setMapVisible(true);
        academiaProfile.setProfileCompleted(true);
        academiaProfile.setPublicLatitude(16.2);
        academiaProfile.setPublicLongitude(80.5);
        academiaProfile.setInstitutionName("Tech University");
        academiaProfile.setDescription("Collaboration description");
        academiaProfile.setTechnologies(Set.of(Technology.GEOAI));
    }

    private void stubCountResult(long result) {
        TypedQuery<Long> countQuery = mock(TypedQuery.class);
        when(countQuery.getSingleResult()).thenReturn(result);
        when(entityManager.createQuery(countQueryCaptor.capture(), eq(Long.class))).thenReturn(countQuery);
    }

    private static String searchPredicate(String field) {
        return "lower(coalesce(p." + field + ", '')) like :search escape '!'";
    }

    /**
     * Verifies that a search term matching only a forbidden field for the given
     * account type returns no results (the field is excluded from the predicate).
     * TRAINER forbids: description, institution, organisationName.
     */
    @Test
    void givenTrainer_whenSearchMatchesOnlyForbiddenDescription_thenNoResults() {
        trainerProfile.setDescription("Private trainer description");
        stubCountResult(0L);

        Page<UserProfile> result = repository.findEligibleMapUsers(
                AccountType.TRAINER,
                null, null, null, null, "Private trainer description", Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isZero();
        assertThat(countQueryCaptor.getValue())
                .contains("u.accountType = :accountType")
                .contains(searchPredicate("organisation"))
                .contains(searchPredicate("designation"))
                .doesNotContain(searchPredicate("description"))
                .doesNotContain(searchPredicate("institution"));
    }

    /**
     * Verifies that a search term matching an approved field for the given
     * account type returns results.
     * TRAINER allows: designation, organisation
     */
    @Test
    void givenTrainer_whenSearchMatchesApprovedOrganisation_thenResultsReturned() {
        trainerProfile.setOrganisation("Geo Learning Solutions");
        stubCountResult(1L);

        Page<UserProfile> result = repository.findEligibleMapUsers(
                AccountType.TRAINER,
                null, null, null, null, "Geo Learning Solutions", Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isOne();
        assertThat(countQueryCaptor.getValue())
                .contains("u.accountType = :accountType")
                .contains(searchPredicate("organisation"))
                .contains(searchPredicate("designation"))
                .doesNotContain(searchPredicate("description"))
                .doesNotContain(searchPredicate("institution"));
    }

    /**
     * Verifies that a search term matching only a forbidden field for LEARNER
     * returns no results (designation is forbidden for LEARNER).
     */
    @Test
    void givenLearner_whenSearchMatchesOnlyForbiddenDesignation_thenNoResults() {
        learnerProfile.setDesignation("Some Designation");
        stubCountResult(0L);

        Page<UserProfile> result = repository.findEligibleMapUsers(
                AccountType.LEARNER,
                null, null, null, null, "Some Designation", Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isZero();
        assertThat(countQueryCaptor.getValue())
                .contains("u.accountType = :accountType")
                .contains(searchPredicate("institution"))
                .contains(searchPredicate("description"))
                .doesNotContain(searchPredicate("designation"));
    }

    /**
     * Verifies that a search term matching an approved field for LEARNER
     * returns results (description is allowed for LEARNER).
     */
    @Test
    void givenLearner_whenSearchMatchesApprovedDescription_thenResultsReturned() {
        learnerProfile.setDescription("Public learner description");
        stubCountResult(1L);

        Page<UserProfile> result = repository.findEligibleMapUsers(
                AccountType.LEARNER,
                null, null, null, null, "Public learner description", Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isOne();
        assertThat(countQueryCaptor.getValue())
                .contains("u.accountType = :accountType")
                .contains(searchPredicate("institution"))
                .contains(searchPredicate("description"))
                .doesNotContain(searchPredicate("designation"));
    }

    /**
     * Verifies that a search term matching only a forbidden field for PARTNER
     * returns no results (description is forbidden for PARTNER).
     */
    @Test
    void givenPartner_whenSearchMatchesOnlyForbiddenDescription_thenNoResults() {
        partnerProfile.setDescription("Private partner description");
        stubCountResult(0L);

        Page<UserProfile> result = repository.findEligibleMapUsers(
                AccountType.PARTNER,
                null, null, null, null, "Private partner description", Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isZero();
        assertThat(countQueryCaptor.getValue())
                .contains("u.accountType = :accountType")
                .contains(searchPredicate("designation"))
                .doesNotContain(searchPredicate("description"))
                .doesNotContain(searchPredicate("institution"))
                .doesNotContain(searchPredicate("organisation"));
    }

    /**
     * Verifies that a search term matching an approved field for PARTNER
     * returns results (designation is allowed for PARTNER).
     */
    @Test
    void givenPartner_whenSearchMatchesApprovedDesignation_thenResultsReturned() {
        partnerProfile.setDesignation("Senior Partner");
        stubCountResult(1L);

        Page<UserProfile> result = repository.findEligibleMapUsers(
                AccountType.PARTNER,
                null, null, null, null, "Senior Partner", Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isOne();
        assertThat(countQueryCaptor.getValue())
                .contains("u.accountType = :accountType")
                .contains(searchPredicate("designation"))
                .doesNotContain(searchPredicate("description"))
                .doesNotContain(searchPredicate("institution"))
                .doesNotContain(searchPredicate("organisation"));
    }

    /**
     * Verifies that a search term matching only a forbidden field for ACADEMIA
     * returns no results (designation is forbidden for ACADEMIA).
     */
    @Test
    void givenAcademia_whenSearchMatchesOnlyForbiddenDesignation_thenNoResults() {
        academiaProfile.setDesignation("Dean of Something");
        stubCountResult(0L);

        Page<UserProfile> result = repository.findEligibleMapUsers(
                AccountType.ACADEMIA,
                null, null, null, null, "Dean of Something", Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isZero();
        assertThat(countQueryCaptor.getValue())
                .contains("u.accountType = :accountType")
                .contains(searchPredicate("organisation"))
                .contains(searchPredicate("description"))
                .doesNotContain(searchPredicate("designation"))
                .doesNotContain(searchPredicate("institution"));
    }

    /**
     * Verifies that a search term matching an approved field for ACADEMIA
     * returns results (description is allowed for ACADEMIA).
     */
    @Test
    void givenAcademia_whenSearchMatchesApprovedDescription_thenResultsReturned() {
        academiaProfile.setDescription("Collaboration description");
        stubCountResult(1L);

        Page<UserProfile> result = repository.findEligibleMapUsers(
                AccountType.ACADEMIA,
                null, null, null, null, "Collaboration description", Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isOne();
        assertThat(countQueryCaptor.getValue())
                .contains("u.accountType = :accountType")
                .contains(searchPredicate("organisation"))
                .contains(searchPredicate("description"))
                .doesNotContain(searchPredicate("designation"))
                .doesNotContain(searchPredicate("institution"));
    }

    /**
     * Verifies backward compatibility: when accountType is null, all fields
     * are included in the search predicate (original behavior preserved).
     * This ensures existing callers that don't specify an accountType still work.
     */
    @Test
    void givenNoAccountType_whenSearchMatchesAnyField_thenResultsReturned() {
        learnerProfile.setInstitution("Backward Compat College");
        stubCountResult(1L);

        Page<UserProfile> result = repository.findEligibleMapUsers(
                null, null, null, null, null, "Backward Compat College", Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isOne();
        assertThat(countQueryCaptor.getValue())
                .doesNotContain("u.accountType = :accountType")
                .contains(searchPredicate("institution"))
                .contains(searchPredicate("organisation"))
                .contains(searchPredicate("designation"))
                .contains(searchPredicate("description"));
    }
}
