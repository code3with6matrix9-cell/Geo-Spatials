package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.GeoCountryPoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface GeoCountryPointRepository extends JpaRepository<GeoCountryPoint, UUID> {

    Optional<GeoCountryPoint> findByCountryId(UUID countryId);
}
