package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.GeoPlace;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GeoPlaceRepository extends JpaRepository<GeoPlace, UUID> {

    List<GeoPlace> findByCountryIdAndActiveTrueOrderByNameAsc(UUID countryId);

    Optional<GeoPlace> findByCountryIdAndStateIdAndNormalizedName(
            UUID countryId,
            UUID stateId,
            String normalizedName);

    List<GeoPlace> findByCountryIdAndNormalizedName(UUID countryId, String normalizedName);
}
