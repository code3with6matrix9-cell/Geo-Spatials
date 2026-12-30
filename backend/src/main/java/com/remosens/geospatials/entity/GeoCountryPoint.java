package com.remosens.geospatials.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Derivation provenance for a country representative point. Coordinates are final
 * WGS84 EPSG:4326 values; the calculation CRS and algorithm are preserved.
 */
@Getter
@Setter
@Entity
@Table(
        name = "geo_country_points",
        uniqueConstraints = @UniqueConstraint(name = "uk_geo_country_points_country", columnNames = "country_id")
)
public class GeoCountryPoint {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "country_id", nullable = false)
    private GeoCountry country;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(nullable = false, length = 80)
    private String algorithm;

    @Column(nullable = false, length = 120)
    private String crs;

    @Column(name = "source_checksum", length = 64)
    private String sourceChecksum;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_release_id")
    private GeoSourceRelease sourceRelease;

    @Column(name = "library_version", length = 80)
    private String libraryVersion;

    @CreationTimestamp
    @Column(name = "derived_at", nullable = false, updatable = false)
    private Instant derivedAt;

    @Column(name = "containment_verified", nullable = false)
    private boolean containmentVerified;
}
