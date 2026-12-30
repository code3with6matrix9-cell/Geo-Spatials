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

/** Canonical country. ISO alpha-2 is the natural key; UUID is the internal identity. */
@Getter
@Setter
@Entity
@Table(
        name = "geo_countries",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_geo_countries_iso_alpha2", columnNames = "iso_alpha2"),
                @UniqueConstraint(name = "uk_geo_countries_normalized_name", columnNames = "normalized_name")
        }
)
public class GeoCountry {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "iso_alpha2", nullable = false, length = 2)
    private String isoAlpha2;

    @Column(name = "iso_alpha3", length = 3)
    private String isoAlpha3;

    @Column(name = "numeric_code", length = 3)
    private String numericCode;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "normalized_name", nullable = false, length = 160)
    private String normalizedName;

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
