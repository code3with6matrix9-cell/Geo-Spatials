package com.remosens.geospatials.service;

import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.repository.ExpertRepository;
import com.remosens.geospatials.repository.LearnerRepository;
import com.remosens.geospatials.repository.OrganisationRepository;
import com.remosens.geospatials.repository.PartnerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class LocationOwnerValidatorTest {

    @Mock
    LearnerRepository learnerRepository;

    @Mock
    ExpertRepository expertRepository;

    @Mock
    PartnerRepository partnerRepository;

    @Mock
    OrganisationRepository organisationRepository;

    @InjectMocks
    LocationOwnerValidator validator;

    @Test
    void resolvesEachExistingOwnerThroughItsRegistrationRepository() {
        UUID learnerId = UUID.randomUUID();
        UUID expertId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        UUID organisationId = UUID.randomUUID();

        when(learnerRepository.existsById(learnerId)).thenReturn(true);
        when(expertRepository.existsById(expertId)).thenReturn(true);
        when(partnerRepository.existsById(partnerId)).thenReturn(true);
        when(organisationRepository.existsById(organisationId)).thenReturn(true);

        assertTrue(validator.exists(RegistrantRole.LEARNER, learnerId));
        assertTrue(validator.exists(RegistrantRole.EXPERT, expertId));
        assertTrue(validator.exists(RegistrantRole.PARTNER, partnerId));
        assertTrue(validator.exists(RegistrantRole.ORGANISATION, organisationId));

        verify(learnerRepository).existsById(learnerId);
        verify(expertRepository).existsById(expertId);
        verify(partnerRepository).existsById(partnerId);
        verify(organisationRepository).existsById(organisationId);
    }

    @Test
    void rejectsMissingOwnerInformation() {
        assertFalse(validator.exists(null, UUID.randomUUID()));
        assertFalse(validator.exists(RegistrantRole.LEARNER, null));
    }

    @Test
    void rejectsAnUnknownOwnerId() {
        UUID ownerId = UUID.randomUUID();
        when(learnerRepository.existsById(ownerId)).thenReturn(false);

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.requireExistingOwner(RegistrantRole.LEARNER, ownerId));
    }

    @Test
    void doesNotCrossResolveAnOwnerAcrossRegistrationRepositories() {
        UUID ownerId = UUID.randomUUID();
        when(learnerRepository.existsById(ownerId)).thenReturn(false);

        assertFalse(validator.exists(RegistrantRole.LEARNER, ownerId));
        verify(expertRepository, never()).existsById(ownerId);
        verify(partnerRepository, never()).existsById(ownerId);
        verify(organisationRepository, never()).existsById(ownerId);
    }
}
