package com.remosens.geospatials.entity;

import com.remosens.geospatials.enums.LocationVerificationSource;
import com.remosens.geospatials.enums.LocationVerificationStatus;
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
        name = "location_verifications",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_location_verifications_owner",
                columnNames = {"owner_type", "owner_id"}
        )
)
public class LocationVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 30)
    private RegistrantRole ownerType;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "canonical_country_id", length = 20)
    private String canonicalCountryId;

    @Column(name = "canonical_state_id", length = 30)
    private String canonicalStateId;

    @Column(name = "canonical_city_id", length = 50)
    private String canonicalCityId;

    @Enumerated(EnumType.STRING)
    @Column(name = "exact_location_status", nullable = false, length = 20)
    private LocationVerificationStatus exactLocationStatus = LocationVerificationStatus.PENDING;

    @Column(name = "admin_verified", nullable = false)
    private boolean adminVerified;

    @Column(name = "admin_verified_at")
    private Instant adminVerifiedAt;

    @Column(name = "verified_by", length = 120)
    private String verifiedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_source", length = 30)
    private LocationVerificationSource verificationSource;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    public void validateVerification() {
        if (ownerType == null || ownerId == null) {
            throw new IllegalStateException("Location verification requires an existing registration owner");
        }
        if (exactLocationStatus == null) {
            exactLocationStatus = LocationVerificationStatus.PENDING;
        }
        if (adminVerified) {
            if (exactLocationStatus != LocationVerificationStatus.APPROVED
                    || adminVerifiedAt == null
                    || verifiedBy == null
                    || verifiedBy.isBlank()) {
                throw new IllegalStateException(
                        "Verified location requires approved status, verification timestamp and verifier");
            }
        }
        if (exactLocationStatus == LocationVerificationStatus.REJECTED
                && (rejectionReason == null || rejectionReason.isBlank())) {
            throw new IllegalStateException("Rejected location verification requires a reason");
        }
        if (exactLocationStatus == LocationVerificationStatus.APPROVED
                && canonicalCountryId == null) {
            throw new IllegalStateException("Approved aggregate location requires a canonical country");
        }
    }
}
