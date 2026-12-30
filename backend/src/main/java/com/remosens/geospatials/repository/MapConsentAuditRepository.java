package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.MapConsentAudit;
import com.remosens.geospatials.enums.RegistrantRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MapConsentAuditRepository extends JpaRepository<MapConsentAudit, UUID> {

    List<MapConsentAudit> findByOwnerTypeAndOwnerIdOrderByCreatedAtDesc(
            RegistrantRole ownerType,
            UUID ownerId);
}
