package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.GeoSourceRelease;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface GeoSourceReleaseRepository extends JpaRepository<GeoSourceRelease, UUID> {

    Optional<GeoSourceRelease> findByProviderAndDatasetAndVersionAndChecksumSha256(
            String provider,
            String dataset,
            String version,
            String checksumSha256);
}
