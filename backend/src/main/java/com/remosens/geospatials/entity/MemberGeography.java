package com.remosens.geospatials.entity;

import com.remosens.geospatials.enums.GeographyMatchSource;
import com.remosens.geospatials.enums.GeographyMatchStatus;
import com.remosens.geospatials.enums.RegistrantRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * The single authoritative member-to-canonical-geography association.
 *
 * <p>Aggregation reads this table (joined to explicit aggregate consent). It never
 * rewrites the original free-text registration fields and it never grants consent.</p>
 */
@Getter
@Setter
@Entity
@Table(
        name = "member_geography",
        uniqueConstraints = @UniqueConstraint(name = "uk_member_geography_owner", columnNames = {"owner_type", "owner_id"})
)
public class MemberGeography {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 30)
    private RegistrantRole ownerType;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "country_id")
    private GeoCountry country;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "state_id")
    private GeoState state;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "place_id")
    private GeoPlace place;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_status", nullable = false, length = 20)
    private GeographyMatchStatus matchStatus = GeographyMatchStatus.UNMATCHED;

    private Double confidence;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_source", nullable = false, length = 30)
    private GeographyMatchSource matchSource = GeographyMatchSource.REGISTRATION;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_release_id")
    private GeoSourceRelease sourceRelease;

    @Column(name = "reviewed_by", length = 120)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void validateAssociation() {
        if (ownerType == null || ownerId == null) {
            throw new IllegalStateException("Member geography requires an existing registration owner");
        }
        if (matchStatus == GeographyMatchStatus.MATCHED && country == null) {
            throw new IllegalStateException("A matched member geography requires a canonical country");
        }
        if (country != null && state != null && state.getCountry() != null
                && !state.getCountry().getId().equals(country.getId())) {
            throw new IllegalStateException("Member geography state must belong to the selected country");
        }
        if (confidence != null && (confidence < 0 || confidence > 1)) {
            throw new IllegalStateException("Member geography confidence must be between 0 and 1");
        }
        if (matchStatus == GeographyMatchStatus.REJECTED
                && (reviewedBy == null || reviewedAt == null)) {
            throw new IllegalStateException("Rejected member geography requires a reviewer and timestamp");
        }
    }
}
