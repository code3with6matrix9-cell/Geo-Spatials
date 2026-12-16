package com.remosens.geospatials.service;

import com.remosens.geospatials.entity.GeoCountry;
import com.remosens.geospatials.entity.GeoMatchCandidate;
import com.remosens.geospatials.entity.GeoPlace;
import com.remosens.geospatials.entity.GeoState;
import com.remosens.geospatials.entity.MemberGeography;
import com.remosens.geospatials.enums.GeographyMatchSource;
import com.remosens.geospatials.enums.GeographyMatchStatus;
import com.remosens.geospatials.enums.MatchCandidateStatus;
import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.repository.GeoCountryRepository;
import com.remosens.geospatials.repository.GeoMatchCandidateRepository;
import com.remosens.geospatials.repository.GeoPlaceRepository;
import com.remosens.geospatials.repository.GeoStateRepository;
import com.remosens.geospatials.repository.MemberGeographyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Controlled matching of existing registration free-text geography to canonical
 * geography.
 *
 * <p>Original registration fields are never modified. Ambiguous matches are queued for
 * human review and are not applied to {@code member_geography} until approved.</p>
 */
@Service
@RequiredArgsConstructor
public class GeographyMatchingService {

    private final MemberGeographyRepository memberGeographyRepository;
    private final GeoMatchCandidateRepository candidateRepository;
    private final GeoCountryRepository countryRepository;
    private final GeoStateRepository stateRepository;
    private final GeoPlaceRepository placeRepository;
    private final MapDomainOwnerValidator ownerValidator;
    private final AggregateCacheService cacheService;

    @Transactional
    public MemberGeography match(
            RegistrantRole ownerType,
            UUID ownerId,
            String countryText,
            String stateText,
            String cityText) {

        ownerValidator.requireExistingOwner(ownerType, ownerId);

        GeoCountry country = findCountry(countryText);
        if (country == null) {
            MemberGeography association = upsert(
                    ownerType, ownerId, null, null, null,
                    GeographyMatchStatus.UNMATCHED, 0.0, null, null);
            cacheService.invalidate();
            return association;
        }

        GeoState state = findState(country, stateText);
        String normalizedState = GeographyNormalizer.normalize(stateText);
        if (normalizedState != null && state == null) {
            MemberGeography association = upsert(
                    ownerType, ownerId, country, null, null,
                    GeographyMatchStatus.AMBIGUOUS, 0.5, null, null);
            recordCandidate(ownerType, ownerId, country, null, null, 0.5,
                    countryText + " / " + stateText + " / " + cityText);
            cacheService.invalidate();
            return association;
        }

        GeoPlace place = findPlace(country, state, cityText);
        double confidence;
        if (place != null) {
            confidence = 1.0;
        } else if (state != null) {
            confidence = 0.85;
        } else {
            confidence = 0.7;
        }

        MemberGeography association = upsert(
                ownerType, ownerId, country, state, place,
                GeographyMatchStatus.MATCHED, confidence, null, null);
        cacheService.invalidate();
        return association;
    }

    @Transactional(readOnly = true)
    public List<GeoMatchCandidate> pendingCandidates() {
        return candidateRepository.findByStatusOrderByCreatedAtAsc(MatchCandidateStatus.PENDING);
    }

    @Transactional
    public MemberGeography reviewCandidate(UUID candidateId, boolean approve, String reviewer) {
        GeoMatchCandidate candidate = candidateRepository.findById(candidateId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown match candidate: " + candidateId));

        candidate.setStatus(approve ? MatchCandidateStatus.APPROVED : MatchCandidateStatus.REJECTED);
        candidateRepository.save(candidate);

        if (!approve) {
            return memberGeographyRepository
                    .findByOwnerTypeAndOwnerId(candidate.getOwnerType(), candidate.getOwnerId())
                    .orElse(null);
        }

        Instant now = Instant.now();
        MemberGeography association = upsert(
                candidate.getOwnerType(),
                candidate.getOwnerId(),
                candidate.getCountry(),
                candidate.getState(),
                candidate.getPlace(),
                GeographyMatchStatus.MATCHED,
                candidate.getConfidence() == null ? 0.9 : candidate.getConfidence(),
                reviewer,
                now);
        cacheService.invalidate();
        return association;
    }

    private void recordCandidate(
            RegistrantRole ownerType,
            UUID ownerId,
            GeoCountry country,
            GeoState state,
            GeoPlace place,
            double confidence,
            String sourceText) {

        GeoMatchCandidate candidate = new GeoMatchCandidate();
        candidate.setOwnerType(ownerType);
        candidate.setOwnerId(ownerId);
        candidate.setCountry(country);
        candidate.setState(state);
        candidate.setPlace(place);
        candidate.setConfidence(confidence);
        candidate.setStatus(MatchCandidateStatus.PENDING);
        candidate.setSourceText(sourceText);
        candidateRepository.save(candidate);
    }

    private MemberGeography upsert(
            RegistrantRole ownerType,
            UUID ownerId,
            GeoCountry country,
            GeoState state,
            GeoPlace place,
            GeographyMatchStatus status,
            double confidence,
            String reviewer,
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
        association.setMatchSource(GeographyMatchSource.REGISTRATION);
        association.setReviewedBy(reviewer);
        association.setReviewedAt(reviewedAt);
        return memberGeographyRepository.save(association);
    }

    private GeoCountry findCountry(String countryText) {
        String normalized = GeographyNormalizer.normalize(countryText);
        if (normalized == null) {
            return null;
        }
        if (countryText != null && countryText.trim().length() == 2) {
            var byCode = countryRepository.findByIsoAlpha2IgnoreCase(countryText.trim());
            if (byCode.isPresent()) {
                return byCode.get();
            }
        }
        return countryRepository.findByNormalizedName(normalized).orElse(null);
    }

    private GeoState findState(GeoCountry country, String stateText) {
        String normalized = GeographyNormalizer.normalize(stateText);
        if (normalized == null) {
            return null;
        }
        var byCode = stateRepository.findByCountryIdAndCodeIgnoreCase(country.getId(), stateText.trim());
        if (byCode.isPresent()) {
            return byCode.get();
        }
        return stateRepository.findByCountryIdAndNormalizedName(country.getId(), normalized).orElse(null);
    }

    private GeoPlace findPlace(GeoCountry country, GeoState state, String cityText) {
        String normalized = GeographyNormalizer.normalize(cityText);
        if (normalized == null) {
            return null;
        }
        if (state != null) {
            var exact = placeRepository.findByCountryIdAndStateIdAndNormalizedName(
                    country.getId(), state.getId(), normalized);
            if (exact.isPresent()) {
                return exact.get();
            }
        }
        List<GeoPlace> matches = placeRepository.findByCountryIdAndNormalizedName(country.getId(), normalized);
        return matches.size() == 1 ? matches.get(0) : null;
    }
}
