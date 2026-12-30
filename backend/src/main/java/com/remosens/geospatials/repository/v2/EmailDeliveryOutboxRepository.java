package com.remosens.geospatials.repository.v2;

import com.remosens.geospatials.entity.v2.EmailDeliveryOutbox;
import com.remosens.geospatials.enums.v2.EmailDeliveryStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface EmailDeliveryOutboxRepository
        extends JpaRepository<EmailDeliveryOutbox, UUID> {

    @Query("""
            select o.id
            from EmailDeliveryOutbox o
            where o.status = :status
              and o.nextAttemptAt <= :now
            order by o.createdAt asc
            """)
    List<UUID> findDueIds(
            @Param("status") EmailDeliveryStatus status,
            @Param("now") Instant now,
            Pageable pageable
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update EmailDeliveryOutbox o
            set o.status = :processingStatus,
                o.claimToken = :claimToken,
                o.claimedAt = :now,
                o.attemptCount = o.attemptCount + 1,
                o.lastAttemptAt = :now
            where o.id = :id
              and o.status = :pendingStatus
              and o.nextAttemptAt <= :now
            """)
    int claim(
            @Param("id") UUID id,
            @Param("pendingStatus") EmailDeliveryStatus pendingStatus,
            @Param("processingStatus") EmailDeliveryStatus processingStatus,
            @Param("claimToken") UUID claimToken,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update EmailDeliveryOutbox o
            set o.status = :sentStatus,
                o.sentAt = :now,
                o.claimToken = null,
                o.claimedAt = null
            where o.id = :id
              and o.status = :processingStatus
              and o.claimToken = :claimToken
            """)
    int markSent(
            @Param("id") UUID id,
            @Param("processingStatus") EmailDeliveryStatus processingStatus,
            @Param("claimToken") UUID claimToken,
            @Param("sentStatus") EmailDeliveryStatus sentStatus,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update EmailDeliveryOutbox o
            set o.status = :nextStatus,
                o.nextAttemptAt = :nextAttemptAt,
                o.claimToken = null,
                o.claimedAt = null
            where o.id = :id
              and o.status = :processingStatus
              and o.claimToken = :claimToken
            """)
    int releaseClaim(
            @Param("id") UUID id,
            @Param("processingStatus") EmailDeliveryStatus processingStatus,
            @Param("claimToken") UUID claimToken,
            @Param("nextStatus") EmailDeliveryStatus nextStatus,
            @Param("nextAttemptAt") Instant nextAttemptAt
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update EmailDeliveryOutbox o
            set o.status = :cancelledStatus,
                o.claimToken = null,
                o.claimedAt = null
            where o.token.id = :tokenId
              and o.status in :cancellableStatuses
            """)
    int cancelUnfinishedByTokenId(
            @Param("tokenId") UUID tokenId,
            @Param("cancelledStatus") EmailDeliveryStatus cancelledStatus,
            @Param("cancellableStatuses")
            Collection<EmailDeliveryStatus> cancellableStatuses
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE email_delivery_outbox o
            SET status = 'CANCELLED', claim_token = NULL, claimed_at = NULL
            WHERE o.status IN ('PENDING', 'PROCESSING')
              AND o.token_id IN (
                  SELECT t.id
                  FROM email_verification_tokens t
                  WHERE t.user_id = :userId
              )
            """, nativeQuery = true)
    int cancelUnfinishedByUserId(@Param("userId") UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update EmailDeliveryOutbox o
            set o.status = :pendingStatus,
                o.claimToken = null,
                o.claimedAt = null,
                o.nextAttemptAt = :now
            where o.status = :processingStatus
              and o.claimedAt < :staleBefore
            """)
    int recoverStaleClaims(
            @Param("processingStatus") EmailDeliveryStatus processingStatus,
            @Param("pendingStatus") EmailDeliveryStatus pendingStatus,
            @Param("staleBefore") Instant staleBefore,
            @Param("now") Instant now
    );
}
