package com.remosens.geospatials.entity;

import com.remosens.geospatials.enums.RegistrantRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(
        name = "map_consents",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_map_consents_owner",
                columnNames = {"owner_type", "owner_id"}
        )
)
public class MapConsent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 30)
    private RegistrantRole ownerType;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "aggregate_consent", nullable = false)
    private boolean aggregateConsent;

    @Column(name = "aggregate_consent_granted_at")
    private Instant aggregateConsentGrantedAt;

    @Column(name = "aggregate_consent_revoked_at")
    private Instant aggregateConsentRevokedAt;

    @Column(name = "policy_version", length = 80)
    private String policyVersion;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    public void validateConsentState() {
        if (ownerType == null || ownerId == null) {
            throw new IllegalStateException("Map consent requires an existing registration owner");
        }
        if (aggregateConsent) {
            if (aggregateConsentGrantedAt == null) {
                throw new IllegalStateException("Active aggregate consent requires a grant timestamp");
            }
            if (aggregateConsentRevokedAt != null) {
                throw new IllegalStateException("Active aggregate consent cannot have a revocation timestamp");
            }
        } else if (aggregateConsentGrantedAt != null && aggregateConsentRevokedAt == null) {
            throw new IllegalStateException("Inactive aggregate consent requires a revocation timestamp");
        }
    }

    public void grantAggregateConsent(Instant grantedAt, String acceptedPolicyVersion) {
        if (grantedAt == null) {
            throw new IllegalArgumentException("Aggregate consent grant timestamp is required");
        }
        if (acceptedPolicyVersion == null || acceptedPolicyVersion.isBlank()) {
            throw new IllegalArgumentException("Aggregate consent policy version is required");
        }
        aggregateConsent = true;
        aggregateConsentGrantedAt = grantedAt;
        aggregateConsentRevokedAt = null;
        policyVersion = acceptedPolicyVersion.trim();
    }

    public void revokeAggregateConsent(Instant revokedAt) {
        if (revokedAt == null) {
            throw new IllegalArgumentException("Aggregate consent revocation timestamp is required");
        }
        if (!aggregateConsent) {
            throw new IllegalStateException("Aggregate consent is already inactive");
        }
        aggregateConsent = false;
        aggregateConsentRevokedAt = revokedAt;
    }
}
