package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.GeoState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GeoStateRepository extends JpaRepository<GeoState, UUID> {

    List<GeoState> findByCountryIdAndActiveTrueOrderByNameAsc(UUID countryId);

    Optional<GeoState> findByCountryIdAndCodeIgnoreCase(UUID countryId, String code);

    Optional<GeoState> findByCountryIdAndNormalizedName(UUID countryId, String normalizedName);
}
