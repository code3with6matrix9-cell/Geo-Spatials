package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.GeoStatePoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface GeoStatePointRepository extends JpaRepository<GeoStatePoint, UUID> {

    Optional<GeoStatePoint> findByStateId(UUID stateId);
}
