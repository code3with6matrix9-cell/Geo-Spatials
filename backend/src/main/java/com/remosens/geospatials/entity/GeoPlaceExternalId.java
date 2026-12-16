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

import java.time.Instant;
import java.util.UUID;

/** Typed external identifier for a place (for example a GeoNames id). */
@Getter
@Setter
@Entity
@Table(
        name = "geo_place_external_ids",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_geo_place_external_ids_identity",
                columnNames = {"provider", "external_id", "source_release_id"}
        )
)
public class GeoPlaceExternalId {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false)
    private GeoPlace place;

    @Column(nullable = false, length = 60)
    private String provider;

    @Column(name = "external_id", nullable = false, length = 120)
    private String externalId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_release_id")
    private GeoSourceRelease sourceRelease;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
