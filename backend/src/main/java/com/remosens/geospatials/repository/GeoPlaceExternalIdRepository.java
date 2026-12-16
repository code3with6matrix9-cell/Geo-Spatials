package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.GeoPlaceExternalId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GeoPlaceExternalIdRepository extends JpaRepository<GeoPlaceExternalId, UUID> {

    Optional<GeoPlaceExternalId> findByProviderAndExternalId(String provider, String externalId);

    List<GeoPlaceExternalId> findByPlaceId(UUID placeId);
}
