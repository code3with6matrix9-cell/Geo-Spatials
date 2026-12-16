package com.remosens.geospatials.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/** Canonical state/UT, always owned by exactly one canonical country. */
@Getter
@Setter
@Entity
@Table(
        name = "geo_states",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_geo_states_country_code", columnNames = {"country_id", "code"}),
                @UniqueConstraint(name = "uk_geo_states_country_name", columnNames = {"country_id", "normalized_name"})
        }
)
public class GeoState {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "country_id", nullable = false)
    private GeoCountry country;

    @Column(nullable = false, length = 24)
    private String code;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(name = "normalized_name", nullable = false, length = 200)
    private String normalizedName;

    @Column(name = "boundary_external_id", length = 160)
    private String boundaryExternalId;

    @Column(nullable = false)
    private boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_release_id")
    private GeoSourceRelease sourceRelease;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
