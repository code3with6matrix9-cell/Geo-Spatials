package com.remosens.geospatials.repository.v2;

import com.remosens.geospatials.entity.v2.EmailVerificationToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EmailVerificationTokenRepository
        extends JpaRepository<EmailVerificationToken, UUID> {

    // Find a verification token using its secure hash.
    Optional<EmailVerificationToken> findByTokenHash(String tokenHash);

    // Find the user's currently active token.
    Optional<EmailVerificationToken> findByUser_IdAndUsedAtIsNullAndRevokedAtIsNull(
            UUID userId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from EmailVerificationToken t where t.id = :tokenId")
    Optional<EmailVerificationToken> findByIdForUpdate(
            @Param("tokenId") UUID tokenId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select t
            from EmailVerificationToken t
            where t.user.id = :userId
              and t.usedAt is null
              and t.revokedAt is null
            """)
    Optional<EmailVerificationToken> findActiveByUserIdForUpdate(
            @Param("userId") UUID userId
    );

    long countByUser_IdAndCreatedAtGreaterThanEqual(
            UUID userId,
            Instant threshold
    );

    @Modifying(flushAutomatically = true)
    @Query("""
            update EmailVerificationToken t
            set t.revokedAt = :revokedAt
            where t.user.id = :userId
              and t.usedAt is null
              and t.revokedAt is null
            """)
    int revokeAllActiveByUserId(
            @Param("userId") UUID userId,
            @Param("revokedAt") Instant revokedAt
    );

    @Modifying(flushAutomatically = true)
    @Query("""
            update EmailVerificationToken t
            set t.revokedAt = :revokedAt
            where t.id = :tokenId
              and t.usedAt is null
              and t.revokedAt is null
            """)
    int revokeIfActive(
            @Param("tokenId") UUID tokenId,
            @Param("revokedAt") Instant revokedAt
    );
}
