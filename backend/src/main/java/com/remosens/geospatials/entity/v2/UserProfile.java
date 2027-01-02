package com.remosens.geospatials.entity.v2;

import com.remosens.geospatials.enums.CollaborationInterest;
import com.remosens.geospatials.enums.ExperienceLevel;
import com.remosens.geospatials.enums.InstitutionType;
import com.remosens.geospatials.enums.LearnerStatus;
import com.remosens.geospatials.enums.LearningGoal;
import com.remosens.geospatials.enums.LearningMode;
import com.remosens.geospatials.enums.OpportunityType;
import com.remosens.geospatials.enums.OrganisationType;
import com.remosens.geospatials.enums.RepresentativeDesignation;
import com.remosens.geospatials.enums.Sector;
import com.remosens.geospatials.enums.TeachingFormat;
import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.ProfileLocationSource;
import com.remosens.geospatials.enums.v2.PublicMapLocationLevel;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

@Entity
@Table(
        name = "user_profiles",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_user_profiles_user",
                        columnNames = "user_id"
                ),
                @UniqueConstraint(
                        name = "uk_user_profiles_public_id",
                        columnNames = "public_id"
                )
        },
        indexes = {
                @Index(
                        name = "idx_user_profiles_location",
                        columnList = "country, state, city"
                ),
                @Index(
                        name = "idx_user_profiles_completed",
                        columnList = "profile_completed"
                )
        }
)
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "profile_completed", nullable = false)
    private boolean profileCompleted;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "consent_to_contact", nullable = false)
    private boolean consentToContact;

    @Builder.Default
    @Column(name = "notify_on_launch", nullable = false)
    private boolean notifyOnLaunch = true;

    /**
     * Dedicated opaque identifier for public map responses. This is distinct
     * from the internal profile/user UUIDs, which are never exposed publicly.
     */
    @Column(name = "public_id", nullable = false, updatable = false)
    private UUID publicId;

    @Builder.Default
    @Column(name = "map_visible", nullable = false)
    private boolean mapVisible = false;

    /**
     * Backend-derived public approximation from canonical representative
     * points. These columns are intentionally separate from the private
     * captured latitude/longitude columns above.
     */
    @Column(name = "public_latitude")
    private Double publicLatitude;

    @Column(name = "public_longitude")
    private Double publicLongitude;

    @Enumerated(EnumType.STRING)
    @Column(name = "public_location_level", length = 20)
    private PublicMapLocationLevel publicLocationLevel;

    @Column(name = "public_location_resolved_at")
    private Instant publicLocationResolvedAt;

    @Column(length = 80)
    private String country;

    @Column(length = 80)
    private String state;

    @Column(length = 80)
    private String city;

    private Double latitude;
    private Double longitude;

    @Column(name = "location_accuracy_metres")
    private Double locationAccuracyMetres;

    @Column(name = "location_captured_at")
    private Instant locationCapturedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "location_source", length = 20)
    private ProfileLocationSource locationSource;

    // LEARNER
    @Enumerated(EnumType.STRING)
    @Column(name = "current_status", length = 30)
    private LearnerStatus currentStatus;

    @Column(length = 150)
    private String institution;

    @Column(name = "field_of_study", length = 150)
    private String fieldOfStudy;

    @Enumerated(EnumType.STRING)
    @Column(name = "experience_level", length = 20)
    private ExperienceLevel experienceLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "learning_mode", length = 20)
    private LearningMode learningMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "learning_goal", length = 30)
    private LearningGoal learningGoal;

    // TRAINER
    @Column(length = 120)
    private String designation;

    @Column(length = 150)
    private String organisation;

    @Column(name = "years_of_experience")
    private Integer yearsOfExperience;

    @Column(name = "linkedin_url", length = 300)
    private String linkedinUrl;

    @Column(name = "portfolio_url", length = 300)
    private String portfolioUrl;

    @Column(length = 600)
    private String bio;

    // PARTNER
    @Column(name = "organisation_name", length = 150)
    private String organisationName;

    @Enumerated(EnumType.STRING)
    @Column(name = "organisation_type", length = 30)
    private OrganisationType organisationType;

    @Column(length = 300)
    private String website;

    @Column(name = "hiring_needs", length = 600)
    private String hiringNeeds;

    // ACADEMIA
    @Column(name = "institution_name", length = 150)
    private String institutionName;

    @Enumerated(EnumType.STRING)
    @Column(name = "institution_type", length = 30)
    private InstitutionType institutionType;

    @Column(name = "official_website", length = 300)
    private String officialWebsite;

    @Enumerated(EnumType.STRING)
    @Column(name = "representative_designation", length = 40)
    private RepresentativeDesignation representativeDesignation;

    @Column(length = 600)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "user_profile_technologies",
            joinColumns = @JoinColumn(name = "user_profile_id", nullable = false)
    )
    @Column(name = "technology", nullable = false, length = 30)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private Set<Technology> technologies = new TreeSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "user_profile_teaching_formats",
            joinColumns = @JoinColumn(name = "user_profile_id", nullable = false)
    )
    @Column(name = "teaching_format", nullable = false, length = 30)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private Set<TeachingFormat> teachingFormats = new TreeSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "user_profile_sectors",
            joinColumns = @JoinColumn(name = "user_profile_id", nullable = false)
    )
    @Column(name = "sector", nullable = false, length = 30)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private Set<Sector> sectors = new TreeSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "user_profile_opportunity_types",
            joinColumns = @JoinColumn(name = "user_profile_id", nullable = false)
    )
    @Column(name = "opportunity_type", nullable = false, length = 30)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private Set<OpportunityType> opportunityTypes = new TreeSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "user_profile_collaboration_interests",
            joinColumns = @JoinColumn(name = "user_profile_id", nullable = false)
    )
    @Column(name = "collaboration_interest", nullable = false, length = 50)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private Set<CollaborationInterest> collaborationInterests = new TreeSet<>();

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (publicId == null) {
            publicId = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = createdAt;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }
}
