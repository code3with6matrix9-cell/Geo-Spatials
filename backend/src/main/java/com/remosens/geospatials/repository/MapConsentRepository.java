package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.MapConsent;
import com.remosens.geospatials.enums.RegistrantRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MapConsentRepository extends JpaRepository<MapConsent, UUID> {

    Optional<MapConsent> findByOwnerTypeAndOwnerId(RegistrantRole ownerType, UUID ownerId);

    boolean existsByOwnerTypeAndOwnerId(RegistrantRole ownerType, UUID ownerId);
}
