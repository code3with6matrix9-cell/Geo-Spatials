package com.remosens.geospatials.service;

import com.remosens.geospatials.dto.LocationVerificationRequest;
import com.remosens.geospatials.dto.LocationVerificationResponse;
import com.remosens.geospatials.entity.GeoCountry;
import com.remosens.geospatials.entity.GeoPlace;
import com.remosens.geospatials.entity.GeoState;
import com.remosens.geospatials.entity.LocationVerification;
import com.remosens.geospatials.entity.MemberGeography;
import com.remosens.geospatials.enums.GeographyMatchSource;
import com.remosens.geospatials.enums.GeographyMatchStatus;
import com.remosens.geospatials.enums.LocationVerificationSource;
import com.remosens.geospatials.enums.LocationVerificationStatus;
import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.repository.GeoCountryRepository;
import com.remosens.geospatials.repository.GeoPlaceRepository;
import com.remosens.geospatials.repository.GeoStateRepository;
import com.remosens.geospatials.repository.LocationVerificationRepository;
import com.remosens.geospatials.repository.MemberGeographyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Administrative location verification.
 *
 * <p>Verification decides canonical geography only. It never grants aggregate
 * consent and never changes location visibility.</p>
 */
@Service
@RequiredArgsConstructor
public class LocationVerificationService {

    private final LocationVerificationRepository verificationRepository;
    private final MemberGeographyRepository memberGeographyRepository;
    private final GeoCountryRepository countryRepository;
    private final GeoStateRepository stateRepository;
    private final GeoPlaceRepository placeRepository;
    private final MapDomainOwnerValidator ownerValidator;
    private final MapConsentService consentService;
    private final AggregateCacheService cacheService;

    @Transactional
    public LocationVerificationResponse verify(
            RegistrantRole ownerType,
            UUID ownerId,
            LocationVerificationRequest request,
            String verifiedBy) {

        ownerValidator.requireExistingOwner(ownerType, ownerId);

        LocationVerification verification = verificationRepository
                .findByOwnerTypeAndOwnerId(ownerType, ownerId)
                .orElseGet(() -> {
                    LocationVerification created = new LocationVerification();
                    created.setOwnerType(ownerType);
                    created.setOwnerId(ownerId);
                    return created;
                });

        verification.setExactLocationStatus(request.verificationStatus());
        verification.setVerificationSource(LocationVerificationSource.ADMINISTRATIVE);
        verification.setVerifiedBy(verifiedBy);

        Instant now = Instant.now();
        GeoCountry country = null;
        GeoState state = null;
        GeoPlace place = null;

        if (request.verificationStatus() == LocationVerificationStatus.APPROVED) {
            country = resolveCountry(request.canonicalCountryId());
            state = resolveState(country, request.canonicalStateId());
            place = resolvePlace(request.canonicalPlaceId());

            verification.setCanonicalCountryId(country.getIsoAlpha2());
            verification.setCanonicalStateId(state != null ? state.getCode() : null);
            verification.setCanonicalCityId(place != null ? place.getId().toString() : null);
            verification.setAdminVerified(true);
            verification.setAdminVerifiedAt(now);
            verification.setRejectionReason(null);

            upsertMemberGeography(
                    ownerType, ownerId, country, state, place,
                    GeographyMatchStatus.MATCHED, 1.0, verifiedBy, now);
        } else if (request.verificationStatus() == LocationVerificationStatus.REJECTED) {
            if (request.reason() == null || request.reason().isBlank()) {
                throw new IllegalArgumentException("A rejection reason is required.");
            }
            verification.setAdminVerified(false);
            verification.setAdminVerifiedAt(null);
            verification.setRejectionReason(request.reason().trim());
            memberGeographyRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId)
                    .ifPresent(existing -> {
                        existing.setMatchStatus(GeographyMatchStatus.REJECTED);
                        existing.setReviewedBy(verifiedBy);
                        existing.setReviewedAt(now);
                        memberGeographyRepository.save(existing);
                    });
        } else {
            verification.setAdminVerified(false);
            verification.setAdminVerifiedAt(null);
        }

        LocationVerification saved = verificationRepository.save(verification);
        cacheService.invalidate();

        boolean consentGranted = consentService.isAggregateConsentActive(ownerType, ownerId);

        return new LocationVerificationResponse(
                saved.getOwnerType(),
                saved.getOwnerId(),
                saved.getExactLocationStatus(),
                saved.getCanonicalCountryId(),
                saved.getCanonicalStateId(),
                saved.getCanonicalCityId(),
                request.locationType(),
                saved.getAdminVerifiedAt(),
                consentGranted);
    }

    private void upsertMemberGeography(
            RegistrantRole ownerType,
            UUID ownerId,
            GeoCountry country,
            GeoState state,
            GeoPlace place,
            GeographyMatchStatus status,
            double confidence,
            String reviewedBy,
            Instant reviewedAt) {

        MemberGeography association = memberGeographyRepository
                .findByOwnerTypeAndOwnerId(ownerType, ownerId)
                .orElseGet(() -> {
                    MemberGeography created = new MemberGeography();
                    created.setOwnerType(ownerType);
                    created.setOwnerId(ownerId);
                    return created;
                });

        association.setCountry(country);
        association.setState(state);
        association.setPlace(place);
        association.setMatchStatus(status);
        association.setConfidence(confidence);
        association.setMatchSource(GeographyMatchSource.ADMINISTRATIVE);
        association.setReviewedBy(reviewedBy);
        association.setReviewedAt(reviewedAt);
        memberGeographyRepository.save(association);
    }

    private GeoCountry resolveCountry(String countryId) {
        if (countryId == null || countryId.isBlank()) {
            throw new IllegalArgumentException("An approved verification requires a canonical country.");
        }
        return countryRepository.findByIsoAlpha2IgnoreCase(countryId.trim())
                .orElseThrow(() -> new IllegalArgumentException("Unknown canonical country: " + countryId));
    }

    private GeoState resolveState(GeoCountry country, String stateId) {
        if (stateId == null || stateId.isBlank()) {
            return null;
        }
        return stateRepository.findByCountryIdAndCodeIgnoreCase(country.getId(), stateId.trim())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown canonical state for country " + country.getIsoAlpha2() + ": " + stateId));
    }

    private GeoPlace resolvePlace(String placeId) {
        if (placeId == null || placeId.isBlank()) {
            return null;
        }
        try {
            UUID id = UUID.fromString(placeId.trim());
            return placeRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown canonical place: " + placeId));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Canonical place id must be a UUID: " + placeId);
        }
    }
}
