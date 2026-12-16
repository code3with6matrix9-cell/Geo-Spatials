package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.UserLocation;
import com.remosens.geospatials.enums.RegistrantRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserLocationRepository extends JpaRepository<UserLocation, UUID> {

    Optional<UserLocation> findByOwnerTypeAndOwnerId(RegistrantRole ownerType, UUID ownerId);

    boolean existsByOwnerTypeAndOwnerId(RegistrantRole ownerType, UUID ownerId);

    @Query("""
            select location
            from UserLocation location
            where location.visibility in (
                com.remosens.geospatials.enums.LocationVisibility.APPROXIMATE,
                com.remosens.geospatials.enums.LocationVisibility.PUBLIC
            )
              and location.visibilityConsent = true
              and location.publicLatitude is not null
              and location.publicLongitude is not null
              and location.ownerType in (
                com.remosens.geospatials.enums.RegistrantRole.LEARNER,
                com.remosens.geospatials.enums.RegistrantRole.EXPERT,
                com.remosens.geospatials.enums.RegistrantRole.PARTNER,
                com.remosens.geospatials.enums.RegistrantRole.ORGANISATION
              )
              and (
                (
                    location.visibility = com.remosens.geospatials.enums.LocationVisibility.APPROXIMATE
                    and (
                        location.ownerType in (
                            com.remosens.geospatials.enums.RegistrantRole.LEARNER,
                            com.remosens.geospatials.enums.RegistrantRole.EXPERT
                        ) and location.locationType in (
                            com.remosens.geospatials.enums.LocationType.CITY,
                            com.remosens.geospatials.enums.LocationType.OFFICE
                        )
                        or location.ownerType in (
                            com.remosens.geospatials.enums.RegistrantRole.PARTNER,
                            com.remosens.geospatials.enums.RegistrantRole.ORGANISATION
                        ) and location.locationType in (
                            com.remosens.geospatials.enums.LocationType.OFFICE,
                            com.remosens.geospatials.enums.LocationType.ORGANIZATION
                        )
                    )
                )
                or (
                    location.visibility = com.remosens.geospatials.enums.LocationVisibility.PUBLIC
                    and location.ownerType in (
                        com.remosens.geospatials.enums.RegistrantRole.PARTNER,
                        com.remosens.geospatials.enums.RegistrantRole.ORGANISATION
                    )
                    and location.locationType in (
                        com.remosens.geospatials.enums.LocationType.OFFICE,
                        com.remosens.geospatials.enums.LocationType.ORGANIZATION
                    )
                )
              )
            """)
    List<UserLocation> findPublicLocations();

    @Query("""
            select location
            from UserLocation location
            where location.visibility in (
                com.remosens.geospatials.enums.LocationVisibility.APPROXIMATE,
                com.remosens.geospatials.enums.LocationVisibility.PUBLIC
            )
              and location.visibilityConsent = true
              and location.ownerType = :ownerType
              and location.publicLatitude is not null
              and location.publicLongitude is not null
              and (
                (
                    location.visibility = com.remosens.geospatials.enums.LocationVisibility.APPROXIMATE
                    and (
                        location.ownerType in (
                            com.remosens.geospatials.enums.RegistrantRole.LEARNER,
                            com.remosens.geospatials.enums.RegistrantRole.EXPERT
                        ) and location.locationType in (
                            com.remosens.geospatials.enums.LocationType.CITY,
                            com.remosens.geospatials.enums.LocationType.OFFICE
                        )
                        or location.ownerType in (
                            com.remosens.geospatials.enums.RegistrantRole.PARTNER,
                            com.remosens.geospatials.enums.RegistrantRole.ORGANISATION
                        ) and location.locationType in (
                            com.remosens.geospatials.enums.LocationType.OFFICE,
                            com.remosens.geospatials.enums.LocationType.ORGANIZATION
                        )
                    )
                )
                or (
                    location.visibility = com.remosens.geospatials.enums.LocationVisibility.PUBLIC
                    and location.ownerType in (
                        com.remosens.geospatials.enums.RegistrantRole.PARTNER,
                        com.remosens.geospatials.enums.RegistrantRole.ORGANISATION
                    )
                    and location.locationType in (
                        com.remosens.geospatials.enums.LocationType.OFFICE,
                        com.remosens.geospatials.enums.LocationType.ORGANIZATION
                    )
                )
              )
            """)
    List<UserLocation> findPublicLocationsByRole(
            @Param("ownerType") RegistrantRole ownerType);
}
