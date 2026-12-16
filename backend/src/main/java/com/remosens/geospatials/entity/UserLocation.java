package com.remosens.geospatials.entity;

import com.remosens.geospatials.enums.LocationSource;
import com.remosens.geospatials.enums.LocationType;
import com.remosens.geospatials.enums.LocationVisibility;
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
        name = "user_locations",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_locations_owner",
                columnNames = {"owner_type", "owner_id"}
        )
)
public class UserLocation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 30)
    private RegistrantRole ownerType;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(nullable = false, length = 80)
    private String country;

    @Column(length = 80)
    private String state;

    @Column(nullable = false, length = 80)
    private String city;

    @Column(name = "address_line", length = 300)
    private String addressLine;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "public_latitude")
    private Double publicLatitude;

    @Column(name = "public_longitude")
    private Double publicLongitude;

    @Enumerated(EnumType.STRING)
    @Column(name = "location_type", nullable = false, length = 30)
    private LocationType locationType = LocationType.CITY;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private LocationVisibility visibility = LocationVisibility.PRIVATE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private LocationSource source = LocationSource.REGISTRATION;

    @Column(name = "visibility_consent", nullable = false)
    private boolean visibilityConsent;

    @Column(name = "visibility_consent_at")
    private Instant visibilityConsentAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    public void enforceVisibilityDefaults() {
        if (visibility == null) {
            visibility = LocationVisibility.PRIVATE;
        }
        validateCoordinatePair("Private", latitude, longitude);

        if (visibility == LocationVisibility.PRIVATE) {
            return;
        }

        validateCoordinatePair("Public", publicLatitude, publicLongitude);
        if (!visibilityConsent) {
            throw new IllegalStateException(
                    "APPROXIMATE and PUBLIC location visibility require explicit visibility consent");
        }
        if (visibilityConsentAt == null) {
            throw new IllegalStateException(
                    "APPROXIMATE and PUBLIC location visibility require a consent timestamp");
        }
        if (publicLatitude == null || publicLongitude == null) {
            throw new IllegalStateException(
                    "APPROXIMATE and PUBLIC locations require approved public coordinates");
        }
        if (latitude != null
                && longitude != null
                && publicLatitude.equals(latitude)
                && publicLongitude.equals(longitude)) {
            throw new IllegalStateException(
                    "Public coordinates must be independently approved approximate or professional coordinates");
        }
        if (visibility == LocationVisibility.PUBLIC) {
            boolean professionalLocation =
                    locationType == LocationType.OFFICE
                            || locationType == LocationType.ORGANIZATION;
            boolean professionalOwner =
                    ownerType == RegistrantRole.PARTNER
                            || ownerType == RegistrantRole.ORGANISATION;
            if (!professionalLocation || !professionalOwner) {
                throw new IllegalStateException(
                        "PUBLIC visibility is restricted to approved partner or organisation locations");
            }
        }
    }

    public void revokeVisibilityConsent() {
        visibility = LocationVisibility.PRIVATE;
        visibilityConsent = false;
        visibilityConsentAt = null;
        publicLatitude = null;
        publicLongitude = null;
    }

    private static void validateCoordinatePair(String label, Double coordinateLatitude, Double coordinateLongitude) {
        if ((coordinateLatitude == null) != (coordinateLongitude == null)) {
            throw new IllegalStateException(label + " latitude and longitude must either both exist or both be null");
        }
        if (coordinateLatitude == null) {
            return;
        }
        if (coordinateLatitude < -90.0 || coordinateLatitude > 90.0) {
            throw new IllegalArgumentException(label + " latitude must be between -90 and 90");
        }
        if (coordinateLongitude < -180.0 || coordinateLongitude > 180.0) {
            throw new IllegalArgumentException(label + " longitude must be between -180 and 180");
        }
    }
}
