package com.remosens.geospatials.service.v2;

import com.remosens.geospatials.dto.ValidationPatterns;
import com.remosens.geospatials.dto.v2.request.LocationRequest;
import com.remosens.geospatials.dto.v2.request.ProfileUpdateRequest;
import com.remosens.geospatials.enums.v2.AccountType;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Account-type-aware validation for profile completion. Bean Validation on the
 * request DTO enforces shape constraints; this component enforces required,
 * optional and forbidden fields based on the persisted V2 account type.
 */
@Component
public class ProfileValidator {

    private static final Pattern HTTP_URL =
            Pattern.compile(ValidationPatterns.HTTP_URL);

    public void validate(
            AccountType accountType,
            ProfileUpdateRequest request,
            Map<String, String> errors
    ) {
        if (request == null) {
            errors.put("request", "Profile request is required");
            return;
        }

        if (request.userId() != null) {
            errors.put("userId", "User identity cannot be supplied in a profile request");
        }
        if (request.email() != null) {
            errors.put("email", "Email cannot be supplied in a profile request");
        }
        if (request.accountType() != null) {
            errors.put("accountType", "Account type cannot be changed through a profile request");
        }

        if (!Boolean.TRUE.equals(request.consentToContact())) {
            errors.put("consentToContact", "Consent to contact must be accepted");
        }

        validateText(errors, "institution", request.institution(), 150);
        validateText(errors, "fieldOfStudy", request.fieldOfStudy(), 150);
        validateText(errors, "designation", request.designation(), 120);
        validateText(errors, "organisation", request.organisation(), 150);
        validateUrl(errors, "linkedinUrl", request.linkedinUrl(), 300);
        validateUrl(errors, "portfolioUrl", request.portfolioUrl(), 300);
        validateText(errors, "bio", request.bio(), 600);
        validateText(errors, "organisationName", request.organisationName(), 150);
        validateUrl(errors, "website", request.website(), 300);
        validateText(errors, "hiringNeeds", request.hiringNeeds(), 600);
        validateText(errors, "institutionName", request.institutionName(), 150);
        validateUrl(errors, "officialWebsite", request.officialWebsite(), 300);
        validateText(errors, "description", request.description(), 600);

        if (request.yearsOfExperience() != null
                && (request.yearsOfExperience() < 0
                || request.yearsOfExperience() > 60)) {
            errors.put(
                    "yearsOfExperience",
                    "Years of experience must be between 0 and 60"
            );
        }

        validateNoNullElements(errors, "technologies", request.technologies());
        validateNoNullElements(errors, "teachingFormats", request.teachingFormats());
        validateNoNullElements(errors, "sectors", request.sectors());
        validateNoNullElements(
                errors,
                "opportunityTypes",
                request.opportunityTypes()
        );
        validateNoNullElements(
                errors,
                "collaborationInterests",
                request.collaborationInterests()
        );
        validateLocation(accountType, request.location(), errors);

        if (accountType == null) {
            errors.put("accountType", "Account type is required");
            return;
        }

        switch (accountType) {
            case LEARNER -> validateLearner(request, errors);
            case TRAINER -> validateTrainer(request, errors);
            case PARTNER -> validatePartner(request, errors);
            case ACADEMIA -> validateAcademia(request, errors);
        }
    }

    private void validateLearner(
            ProfileUpdateRequest request,
            Map<String, String> errors
    ) {
        requireNotNull(errors, "currentStatus", request.currentStatus(),
                "Choose your current status");
        requireText(errors, "institution", request.institution(),
                "Enter your college, university or organisation");
        requireNotNull(errors, "experienceLevel", request.experienceLevel(),
                "Choose your experience level");
        requireNotNull(errors, "learningMode", request.learningMode(),
                "Choose how you want to learn");
        requireNotNull(errors, "learningGoal", request.learningGoal(),
                "Choose your main goal");
        requireNonEmpty(errors, "technologies", request.technologies(),
                "Choose at least one technology");
        forbid(errors, "designation", request.designation());
        forbid(errors, "organisation", request.organisation());
        forbid(errors, "yearsOfExperience", request.yearsOfExperience());
        forbid(errors, "linkedinUrl", request.linkedinUrl());
        forbid(errors, "portfolioUrl", request.portfolioUrl());
        forbid(errors, "bio", request.bio());
        forbidCollection(errors, "teachingFormats", request.teachingFormats());
        forbid(errors, "organisationName", request.organisationName());
        forbid(errors, "organisationType", request.organisationType());
        forbid(errors, "website", request.website());
        forbidCollection(errors, "sectors", request.sectors());
        forbidCollection(errors, "opportunityTypes", request.opportunityTypes());
        forbid(errors, "hiringNeeds", request.hiringNeeds());
        forbid(errors, "institutionName", request.institutionName());
        forbid(errors, "institutionType", request.institutionType());
        forbid(errors, "officialWebsite", request.officialWebsite());
        forbid(errors, "representativeDesignation", request.representativeDesignation());
        forbidCollection(errors, "collaborationInterests", request.collaborationInterests());
    }

    private void validateTrainer(
            ProfileUpdateRequest request,
            Map<String, String> errors
    ) {
        requireNonEmpty(errors, "technologies", request.technologies(),
                "Choose at least one area of expertise");
        requireNonEmpty(errors, "teachingFormats", request.teachingFormats(),
                "Choose at least one way you want to teach");
        forbid(errors, "currentStatus", request.currentStatus());
        forbid(errors, "institution", request.institution());
        forbid(errors, "fieldOfStudy", request.fieldOfStudy());
        forbid(errors, "experienceLevel", request.experienceLevel());
        forbid(errors, "learningMode", request.learningMode());
        forbid(errors, "learningGoal", request.learningGoal());
        forbid(errors, "description", request.description());
        forbid(errors, "organisationName", request.organisationName());
        forbid(errors, "organisationType", request.organisationType());
        forbid(errors, "website", request.website());
        forbidCollection(errors, "sectors", request.sectors());
        forbidCollection(errors, "opportunityTypes", request.opportunityTypes());
        forbid(errors, "hiringNeeds", request.hiringNeeds());
        forbid(errors, "institutionName", request.institutionName());
        forbid(errors, "institutionType", request.institutionType());
        forbid(errors, "officialWebsite", request.officialWebsite());
        forbid(errors, "representativeDesignation", request.representativeDesignation());
        forbidCollection(errors, "collaborationInterests", request.collaborationInterests());
    }

    private void validatePartner(
            ProfileUpdateRequest request,
            Map<String, String> errors
    ) {
        requireText(errors, "organisationName", request.organisationName(),
                "Enter your organisation name");
        requireNotNull(errors, "organisationType", request.organisationType(),
                "Choose your organisation type");
        requireNonEmpty(errors, "technologies", request.technologies(),
                "Choose at least one technology");
        requireNonEmpty(errors, "sectors", request.sectors(),
                "Choose at least one sector");
        requireNonEmpty(errors, "opportunityTypes", request.opportunityTypes(),
                "Choose at least one opportunity type");
        forbid(errors, "currentStatus", request.currentStatus());
        forbid(errors, "institution", request.institution());
        forbid(errors, "fieldOfStudy", request.fieldOfStudy());
        forbid(errors, "experienceLevel", request.experienceLevel());
        forbid(errors, "learningMode", request.learningMode());
        forbid(errors, "learningGoal", request.learningGoal());
        forbid(errors, "organisation", request.organisation());
        forbid(errors, "yearsOfExperience", request.yearsOfExperience());
        forbid(errors, "linkedinUrl", request.linkedinUrl());
        forbid(errors, "portfolioUrl", request.portfolioUrl());
        forbid(errors, "bio", request.bio());
        forbidCollection(errors, "teachingFormats", request.teachingFormats());
        forbid(errors, "institutionName", request.institutionName());
        forbid(errors, "institutionType", request.institutionType());
        forbid(errors, "officialWebsite", request.officialWebsite());
        forbid(errors, "representativeDesignation", request.representativeDesignation());
        forbidCollection(errors, "collaborationInterests", request.collaborationInterests());
        forbid(errors, "description", request.description());
    }

    private void validateAcademia(
            ProfileUpdateRequest request,
            Map<String, String> errors
    ) {
        requireText(errors, "institutionName", request.institutionName(),
                "Enter the institution name");
        requireNotNull(errors, "institutionType", request.institutionType(),
                "Choose the institution type");
        requireNotNull(errors, "representativeDesignation",
                request.representativeDesignation(),
                "Choose the representative's designation");
        requireNonEmpty(errors, "collaborationInterests",
                request.collaborationInterests(),
                "Choose at least one collaboration interest");
        forbid(errors, "currentStatus", request.currentStatus());
        forbid(errors, "institution", request.institution());
        forbid(errors, "fieldOfStudy", request.fieldOfStudy());
        forbid(errors, "experienceLevel", request.experienceLevel());
        forbid(errors, "learningMode", request.learningMode());
        forbid(errors, "learningGoal", request.learningGoal());
        forbid(errors, "designation", request.designation());
        forbid(errors, "organisation", request.organisation());
        forbid(errors, "yearsOfExperience", request.yearsOfExperience());
        forbid(errors, "linkedinUrl", request.linkedinUrl());
        forbid(errors, "portfolioUrl", request.portfolioUrl());
        forbid(errors, "bio", request.bio());
        forbidCollection(errors, "teachingFormats", request.teachingFormats());
        forbid(errors, "organisationName", request.organisationName());
        forbid(errors, "organisationType", request.organisationType());
        forbid(errors, "website", request.website());
        forbidCollection(errors, "sectors", request.sectors());
        forbidCollection(errors, "opportunityTypes", request.opportunityTypes());
        forbid(errors, "hiringNeeds", request.hiringNeeds());
    }

    public void validateLocation(
            AccountType accountType,
            LocationRequest location,
            Map<String, String> errors
    ) {
        if (location == null) {
            errors.put("location", "Location is required");
            return;
        }

        requireText(errors, "location.country", location.country(),
                "Country is required");
        validateText(errors, "location.state", location.state(), 80);
        requireText(errors, "location.city", location.city(),
                "City is required");
        if (accountType == AccountType.ACADEMIA) {
            requireText(errors, "location.state", location.state(),
                    "State is required for Academia");
        }
        if (location.source() == null) {
            errors.put("location.source", "Location source is required");
        }

        Double latitude = location.latitude();
        Double longitude = location.longitude();

        if ((latitude == null) != (longitude == null)) {
            errors.put(
                    "location.latitude",
                    "Latitude and longitude must both be provided or both be omitted"
            );
            errors.put(
                    "location.longitude",
                    "Latitude and longitude must both be provided or both be omitted"
            );
        }

        if (latitude != null
                && (!Double.isFinite(latitude)
                || latitude < -90.0
                || latitude > 90.0)) {
            errors.put(
                    "location.latitude",
                    "Latitude must be between -90 and 90"
            );
        }
        if (longitude != null
                && (!Double.isFinite(longitude)
                || longitude < -180.0
                || longitude > 180.0)) {
            errors.put(
                    "location.longitude",
                    "Longitude must be between -180 and 180"
            );
        }
        if (location.accuracyMetres() != null
                && (!Double.isFinite(location.accuracyMetres())
                || location.accuracyMetres() < 0.0)) {
            errors.put(
                    "location.accuracyMetres",
                    "Accuracy must be a finite non-negative number"
            );
        }
    }

    private void requireText(
            Map<String, String> errors,
            String field,
            String value,
            String message
    ) {
        if (!hasText(value)) {
            errors.putIfAbsent(field, message);
        }
    }

    private void requireNotNull(
            Map<String, String> errors,
            String field,
            Object value,
            String message
    ) {
        if (value == null) {
            errors.putIfAbsent(field, message);
        }
    }

    private void requireNonEmpty(
            Map<String, String> errors,
            String field,
            Collection<?> values,
            String message
    ) {
        if (values == null || values.isEmpty()) {
            errors.putIfAbsent(field, message);
        }
    }

    private void forbid(
            Map<String, String> errors,
            String field,
            Object value
    ) {
        if (value instanceof String stringValue) {
            if (hasText(stringValue)) {
                errors.put(field, "This field is not valid for your account type");
            }
        } else if (value != null) {
            errors.put(field, "This field is not valid for your account type");
        }
    }

    private void forbidCollection(
            Map<String, String> errors,
            String field,
            Collection<?> values
    ) {
        if (values != null && !values.isEmpty()) {
            errors.put(field, "This field is not valid for your account type");
        }
    }

    private void validateText(
            Map<String, String> errors,
            String field,
            String value,
            int maxLength
    ) {
        if (value != null && value.length() > maxLength) {
            errors.put(
                    field,
                    "Cannot exceed " + maxLength + " characters"
            );
        }
    }

    private void validateUrl(
            Map<String, String> errors,
            String field,
            String value,
            int maxLength
    ) {
        if (value == null) {
            return;
        }
        validateText(errors, field, value, maxLength);
        if (!HTTP_URL.matcher(value).matches()) {
            errors.put(
                    field,
                    "Enter a full link starting with http:// or https://"
            );
        }
    }

    private void validateNoNullElements(
            Map<String, String> errors,
            String field,
            Collection<?> values
    ) {
        if (values == null) {
            return;
        }
        for (Object value : values) {
            if (value == null) {
                errors.put(field, "Selection cannot be empty");
                return;
            }
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
