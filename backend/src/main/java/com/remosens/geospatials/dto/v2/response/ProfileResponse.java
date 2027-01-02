package com.remosens.geospatials.dto.v2.response;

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
import lombok.Builder;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Builder
public record ProfileResponse(
        UUID userId,
        String fullName,
        String email,
        String mobileNumber,
        AccountType accountType,

        boolean profileCompleted,
        Instant completedAt,
        Instant createdAt,
        Instant updatedAt,

        Boolean consentToContact,
        Boolean notifyOnLaunch,
        boolean mapVisible,
        Set<Technology> technologies,
        LocationResponse location,

        // LEARNER
        LearnerStatus currentStatus,
        String institution,
        String fieldOfStudy,
        ExperienceLevel experienceLevel,
        LearningMode learningMode,
        LearningGoal learningGoal,

        // TRAINER
        String designation,
        String organisation,
        Integer yearsOfExperience,
        String linkedinUrl,
        String portfolioUrl,
        String bio,
        Set<TeachingFormat> teachingFormats,

        // PARTNER
        String organisationName,
        OrganisationType organisationType,
        String website,
        Set<Sector> sectors,
        Set<OpportunityType> opportunityTypes,
        String hiringNeeds,

        // ACADEMIA
        String institutionName,
        InstitutionType institutionType,
        String officialWebsite,
        RepresentativeDesignation representativeDesignation,
        Set<CollaborationInterest> collaborationInterests,
        String description
) {
}
