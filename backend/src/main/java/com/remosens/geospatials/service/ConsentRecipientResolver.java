package com.remosens.geospatials.service;

import com.remosens.geospatials.entity.BaseRegistration;
import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.repository.ExpertRepository;
import com.remosens.geospatials.repository.LearnerRepository;
import com.remosens.geospatials.repository.OrganisationRepository;
import com.remosens.geospatials.repository.PartnerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Resolves the registration email for a consent-link recipient without exposing it publicly. */
@Component
@RequiredArgsConstructor
public class ConsentRecipientResolver {

    private final LearnerRepository learnerRepository;
    private final ExpertRepository expertRepository;
    private final PartnerRepository partnerRepository;
    private final OrganisationRepository organisationRepository;

    public String emailFor(RegistrantRole ownerType, UUID ownerId) {
        BaseRegistration owner = switch (ownerType) {
            case LEARNER -> learnerRepository.findById(ownerId).orElse(null);
            case EXPERT -> expertRepository.findById(ownerId).orElse(null);
            case PARTNER -> partnerRepository.findById(ownerId).orElse(null);
            case ORGANISATION -> organisationRepository.findById(ownerId).orElse(null);
        };
        if (owner == null || owner.getEmail() == null || owner.getEmail().isBlank()) {
            throw new IllegalStateException("No delivery email is available for the selected registration");
        }
        return owner.getEmail();
    }
}
