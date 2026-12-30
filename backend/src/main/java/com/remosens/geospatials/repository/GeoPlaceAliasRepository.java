package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.GeoPlaceAlias;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GeoPlaceAliasRepository extends JpaRepository<GeoPlaceAlias, UUID> {

    List<GeoPlaceAlias> findByPlaceId(UUID placeId);

    List<GeoPlaceAlias> findByNormalizedAlias(String normalizedAlias);
}
