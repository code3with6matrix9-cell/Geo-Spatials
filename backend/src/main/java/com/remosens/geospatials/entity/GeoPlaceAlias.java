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
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/** Alternate name for a canonical place. Used for controlled matching, never auto-merged. */
@Getter
@Setter
@Entity
@Table(name = "geo_place_aliases")
public class GeoPlaceAlias {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false)
    private GeoPlace place;

    @Column(nullable = false, length = 240)
    private String alias;

    @Column(name = "normalized_alias", nullable = false, length = 240)
    private String normalizedAlias;

    @Column(length = 16)
    private String language;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
