package com.remosens.geospatials.service;

import com.remosens.geospatials.enums.RegistrantRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class MapDomainOwnerValidator {

    private final LocationOwnerValidator locationOwnerValidator;

    public boolean exists(RegistrantRole ownerType, UUID ownerId) {
        return locationOwnerValidator.exists(ownerType, ownerId);
    }

    public void requireExistingOwner(RegistrantRole ownerType, UUID ownerId) {
        locationOwnerValidator.requireExistingOwner(ownerType, ownerId);
    }
}
