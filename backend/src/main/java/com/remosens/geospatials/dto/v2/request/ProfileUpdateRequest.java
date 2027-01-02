package com.remosens.geospatials.dto.v2.request;

import com.remosens.geospatials.dto.ValidationPatterns;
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
import com.remosens.geospatials.enums.v2.AccountType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.util.Set;
import java.util.UUID;

/**
 * Full-replacement request for {@code PUT /api/v2/profile/me}. The server
 * takes identity and account type exclusively from the authenticated V2 user.
 * The identity/account fields below exist only to reject attempts to supply
 * them in the profile request; they are never used as authorization input.
 */
@Builder
public record ProfileUpdateRequest(
        UUID userId,
        String email,
        AccountType accountType,

        @NotNull(message = "Consent to contact is required")
        @AssertTrue(message = "Consent to contact must be accepted")
        Boolean consentToContact,

        Boolean notifyOnLaunch,

        /**
         * Explicit opt-in for the public discovery map. Defaults to false and
         * is independent of consentToContact/notifyOnLaunch.
         */
        Boolean mapVisible,

        Set<@NotNull(message = "Technology cannot be empty") Technology> technologies,

        // LEARNER
        LearnerStatus currentStatus,
        @Size(max = 150, message = "Institution cannot exceed 150 characters")
        String institution,
        @Size(max = 150, message = "Field of study cannot exceed 150 characters")
        String fieldOfStudy,
        ExperienceLevel experienceLevel,
        LearningMode learningMode,
        LearningGoal learningGoal,

        // TRAINER
        @Size(max = 120, message = "Designation cannot exceed 120 characters")
        String designation,
        @Size(max = 150, message = "Organisation cannot exceed 150 characters")
        String organisation,
        @Min(value = 0, message = "Years of experience cannot be negative")
        @Max(value = 60, message = "Years of experience cannot exceed 60")
        Integer yearsOfExperience,
        @Pattern(
                regexp = ValidationPatterns.HTTP_URL,
                message = "Enter a full link starting with http:// or https://"
        )
        @Size(max = 300, message = "LinkedIn URL cannot exceed 300 characters")
        String linkedinUrl,
        @Pattern(
                regexp = ValidationPatterns.HTTP_URL,
                message = "Enter a full link starting with http:// or https://"
        )
        @Size(max = 300, message = "Portfolio URL cannot exceed 300 characters")
        String portfolioUrl,
        @Size(max = 600, message = "Bio cannot exceed 600 characters")
        String bio,
        Set<@NotNull(message = "Teaching format cannot be empty") TeachingFormat> teachingFormats,

        // PARTNER
        @Size(max = 150, message = "Organisation name cannot exceed 150 characters")
        String organisationName,
        OrganisationType organisationType,
        @Pattern(
                regexp = ValidationPatterns.HTTP_URL,
                message = "Enter a full link starting with http:// or https://"
        )
        @Size(max = 300, message = "Website cannot exceed 300 characters")
        String website,
        Set<@NotNull(message = "Sector cannot be empty") Sector> sectors,
        Set<@NotNull(message = "Opportunity type cannot be empty") OpportunityType> opportunityTypes,
        @Size(max = 600, message = "Hiring needs cannot exceed 600 characters")
        String hiringNeeds,

        // ACADEMIA
        @Size(max = 150, message = "Institution name cannot exceed 150 characters")
        String institutionName,
        InstitutionType institutionType,
        @Pattern(
                regexp = ValidationPatterns.HTTP_URL,
                message = "Enter a full link starting with http:// or https://"
        )
        @Size(max = 300, message = "Official website cannot exceed 300 characters")
        String officialWebsite,
        RepresentativeDesignation representativeDesignation,
        Set<@NotNull(message = "Collaboration interest cannot be empty")
                CollaborationInterest> collaborationInterests,
        @Size(max = 600, message = "Description cannot exceed 600 characters")
        String description,

        @NotNull(message = "Location is required")
        @Valid
        LocationRequest location
) {

    @Override
    public String toString() {
        return "ProfileUpdateRequest[consentToContact=" + consentToContact
                + ", notifyOnLaunch=" + notifyOnLaunch
                + ", technologies=" + technologies
                + ", accountType=" + accountType + "]";
    }
}
