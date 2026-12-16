package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.GeoCountry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GeoCountryRepository extends JpaRepository<GeoCountry, UUID> {

    Optional<GeoCountry> findByIsoAlpha2IgnoreCase(String isoAlpha2);

    Optional<GeoCountry> findByNormalizedName(String normalizedName);

    List<GeoCountry> findByActiveTrueOrderByNameAsc();
}
