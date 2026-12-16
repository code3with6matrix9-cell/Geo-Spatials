package com.remosens.geospatials.service;

import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.repository.ExpertRepository;
import com.remosens.geospatials.repository.LearnerRepository;
import com.remosens.geospatials.repository.OrganisationRepository;
import com.remosens.geospatials.repository.PartnerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class LocationOwnerValidator {

    private final LearnerRepository learnerRepository;
    private final ExpertRepository expertRepository;
    private final PartnerRepository partnerRepository;
    private final OrganisationRepository organisationRepository;

    public boolean exists(RegistrantRole ownerType, UUID ownerId) {
        if (ownerType == null || ownerId == null) {
            return false;
        }

        return switch (ownerType) {
            case LEARNER -> learnerRepository.existsById(ownerId);
            case EXPERT -> expertRepository.existsById(ownerId);
            case PARTNER -> partnerRepository.existsById(ownerId);
            case ORGANISATION -> organisationRepository.existsById(ownerId);
        };
    }

    public void requireExistingOwner(RegistrantRole ownerType, UUID ownerId) {
        if (!exists(ownerType, ownerId)) {
            throw new IllegalArgumentException(
                    "Location owner does not exist for type " + ownerType + " and id " + ownerId);
        }
    }
}
