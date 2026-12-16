package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.LocationVerification;
import com.remosens.geospatials.enums.RegistrantRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface LocationVerificationRepository extends JpaRepository<LocationVerification, UUID> {

    Optional<LocationVerification> findByOwnerTypeAndOwnerId(RegistrantRole ownerType, UUID ownerId);

    boolean existsByOwnerTypeAndOwnerId(RegistrantRole ownerType, UUID ownerId);
}
