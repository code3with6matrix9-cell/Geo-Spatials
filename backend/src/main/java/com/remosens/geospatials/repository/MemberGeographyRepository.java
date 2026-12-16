package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.MemberGeography;
import com.remosens.geospatials.enums.RegistrantRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MemberGeographyRepository extends JpaRepository<MemberGeography, UUID> {

    Optional<MemberGeography> findByOwnerTypeAndOwnerId(RegistrantRole ownerType, UUID ownerId);

    boolean existsByOwnerTypeAndOwnerId(RegistrantRole ownerType, UUID ownerId);

    /**
     * Exact eligible counts grouped by country, state and role.
     *
     * <p>Eligibility is explicit aggregate consent plus a matched canonical
     * geography. This is the only place aggregate counts are read. Results are
     * suppressed in the privacy service before leaving the server.</p>
     */
    @Query(value = """
            SELECT mg.country_id AS "countryId",
                   c.iso_alpha2 AS "countryIso2",
                   c.name AS "countryName",
                   mg.state_id AS "stateId",
                   s.code AS "stateCode",
                   s.name AS "stateName",
                   mg.owner_type AS "role",
                   COUNT(*) AS "total"
            FROM member_geography mg
            JOIN map_consents mc
              ON mc.owner_type = mg.owner_type
             AND mc.owner_id = mg.owner_id
            JOIN geo_countries c ON c.id = mg.country_id
            LEFT JOIN geo_states s ON s.id = mg.state_id
            WHERE mc.aggregate_consent = TRUE
              AND mg.match_status = 'MATCHED'
            GROUP BY mg.country_id, c.iso_alpha2, c.name, mg.state_id, s.code, s.name, mg.owner_type
            """, nativeQuery = true)
    List<AggregateCountRow> aggregateEligibleCounts();
}
