package com.remosens.geospatials.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Immutable provenance record for an imported geographic source artifact. */
@Getter
@Setter
@Entity
@Table(
        name = "geo_source_releases",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_geo_source_release_identity",
                columnNames = {"provider", "dataset", "version", "checksum_sha256"}
        )
)
public class GeoSourceRelease {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 60)
    private String provider;

    @Column(nullable = false, length = 80)
    private String dataset;

    @Column(nullable = false, length = 80)
    private String version;

    @Column(name = "release_date")
    private LocalDate releaseDate;

    @Column(name = "license_id", length = 80)
    private String licenseId;

    @Column(name = "license_url", length = 300)
    private String licenseUrl;

    @Column(length = 800)
    private String attribution;

    @Column(name = "artifact_url", length = 600)
    private String artifactUrl;

    @Column(name = "checksum_sha256", nullable = false, length = 64)
    private String checksumSha256;

    @CreationTimestamp
    @Column(name = "imported_at", nullable = false, updatable = false)
    private Instant importedAt;

    @Column(length = 1000)
    private String notes;
}
