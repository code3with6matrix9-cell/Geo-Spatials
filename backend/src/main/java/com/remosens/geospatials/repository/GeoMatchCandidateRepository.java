package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.GeoMatchCandidate;
import com.remosens.geospatials.enums.MatchCandidateStatus;
import com.remosens.geospatials.enums.RegistrantRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GeoMatchCandidateRepository extends JpaRepository<GeoMatchCandidate, UUID> {

    List<GeoMatchCandidate> findByStatusOrderByCreatedAtAsc(MatchCandidateStatus status);

    List<GeoMatchCandidate> findByOwnerTypeAndOwnerIdOrderByCreatedAtDesc(
            RegistrantRole ownerType,
            UUID ownerId);
}
