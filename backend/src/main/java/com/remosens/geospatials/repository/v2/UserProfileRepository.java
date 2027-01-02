package com.remosens.geospatials.repository.v2;

import com.remosens.geospatials.entity.v2.UserProfile;
import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserProfileRepository
        extends JpaRepository<UserProfile, UUID>, UserProfilePublicMapRepository {

    @Query("select p from UserProfile p where p.user.id = :userId")
    Optional<UserProfile> findByUserId(@Param("userId") UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from UserProfile p where p.user.id = :userId")
    Optional<UserProfile> findByUserIdForUpdate(@Param("userId") UUID userId);

    boolean existsByUserId(UUID userId);

    /*
     * Public map queries only ever select profiles that are explicitly
     * map-visible, profile-complete, attached to an email-verified V2 user, and
     * carry a valid backend-derived public coordinate pair. The dynamic
     * paginated search lives in UserProfilePublicMapRepositoryImpl; all
     * user-controlled values are typed bound parameters and results are always
     * bounded by Pageable.
     */
    @Query("""
            select p from UserProfile p join fetch p.user u
            where p.publicId = :publicId
              and p.mapVisible = true
              and p.profileCompleted = true
              and u.emailVerified = true
              and p.publicLatitude is not null
              and p.publicLongitude is not null
              and p.publicLatitude between -90.0 and 90.0
              and p.publicLongitude between -180.0 and 180.0
            """)
    Optional<UserProfile> findEligibleMapUserByPublicId(
            @Param("publicId") UUID publicId
    );

    @Query("""
            select distinct u.accountType
            from UserProfile p join p.user u
            where p.mapVisible = true
              and p.profileCompleted = true
              and u.emailVerified = true
              and p.publicLatitude is not null
              and p.publicLongitude is not null
              and p.publicLatitude between -90.0 and 90.0
              and p.publicLongitude between -180.0 and 180.0
            order by u.accountType
            """)
    List<AccountType> findEligibleMapAccountTypes();

    @Query("""
            select distinct p.country
            from UserProfile p join p.user u
            where p.mapVisible = true
              and p.profileCompleted = true
              and u.emailVerified = true
              and p.publicLatitude is not null
              and p.publicLongitude is not null
              and p.publicLatitude between -90.0 and 90.0
              and p.publicLongitude between -180.0 and 180.0
              and p.country is not null
              and trim(p.country) <> ''
            order by p.country
            """)
    List<String> findEligibleMapCountries();

    @Query("""
            select distinct new com.remosens.geospatials.repository.v2.PublicMapStateRow(
                p.country,
                p.state
            )
            from UserProfile p join p.user u
            where p.mapVisible = true
              and p.profileCompleted = true
              and u.emailVerified = true
              and p.publicLatitude is not null
              and p.publicLongitude is not null
              and p.publicLatitude between -90.0 and 90.0
              and p.publicLongitude between -180.0 and 180.0
              and p.country is not null
              and trim(p.country) <> ''
              and p.state is not null
              and trim(p.state) <> ''
            order by p.country, p.state
            """)
    List<PublicMapStateRow> findEligibleMapStates();

    @Query("""
            select distinct new com.remosens.geospatials.repository.v2.PublicMapCityRow(
                p.country,
                p.state,
                p.city
            )
            from UserProfile p join p.user u
            where p.mapVisible = true
              and p.profileCompleted = true
              and u.emailVerified = true
              and p.publicLatitude is not null
              and p.publicLongitude is not null
              and p.publicLatitude between -90.0 and 90.0
              and p.publicLongitude between -180.0 and 180.0
              and p.country is not null
              and trim(p.country) <> ''
              and p.city is not null
              and trim(p.city) <> ''
            order by p.country, p.state, p.city
            """)
    List<PublicMapCityRow> findEligibleMapCities();

    @Query("""
            select distinct t
            from UserProfile p join p.user u join p.technologies t
            where p.mapVisible = true
              and p.profileCompleted = true
              and u.emailVerified = true
              and p.publicLatitude is not null
              and p.publicLongitude is not null
              and p.publicLatitude between -90.0 and 90.0
              and p.publicLongitude between -180.0 and 180.0
            order by t
            """)
    List<Technology> findEligibleMapTechnologies();
}
