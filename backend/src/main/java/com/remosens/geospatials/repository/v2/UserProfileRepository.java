package com.remosens.geospatials.repository.v2;

import com.remosens.geospatials.entity.v2.UserProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserProfileRepository
        extends JpaRepository<UserProfile, UUID> {

    @Query("select p from UserProfile p where p.user.id = :userId")
    Optional<UserProfile> findByUserId(@Param("userId") UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from UserProfile p where p.user.id = :userId")
    Optional<UserProfile> findByUserIdForUpdate(@Param("userId") UUID userId);

    boolean existsByUserId(UUID userId);
}
