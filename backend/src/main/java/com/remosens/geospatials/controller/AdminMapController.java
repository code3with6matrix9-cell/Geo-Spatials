package com.remosens.geospatials.controller;

import com.remosens.geospatials.dto.ConsentLinkCreateRequest;
import com.remosens.geospatials.dto.ConsentLinkCreateResponse;
import com.remosens.geospatials.dto.ConsentRevokeRequest;
import com.remosens.geospatials.dto.ConsentRevokeResponse;
import com.remosens.geospatials.dto.GeographyMatchRequest;
import com.remosens.geospatials.dto.LocationVerificationRequest;
import com.remosens.geospatials.dto.LocationVerificationResponse;
import com.remosens.geospatials.dto.MatchCandidateResponse;
import com.remosens.geospatials.dto.MatchCandidateReviewRequest;
import com.remosens.geospatials.entity.GeoMatchCandidate;
import com.remosens.geospatials.entity.MapConsent;
import com.remosens.geospatials.enums.ConsentActorType;
import com.remosens.geospatials.enums.ConsentScope;
import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.service.ConsentLinkService;
import com.remosens.geospatials.service.GeoImportService;
import com.remosens.geospatials.service.GeographyMatchingService;
import com.remosens.geospatials.service.LocationVerificationService;
import com.remosens.geospatials.service.MapConsentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Administrative map operations. All routes are under {@code /api/v1/admin/**} and
 * therefore require {@code ROLE_ADMIN}. None of these operations grant consent
 * implicitly, and none modify original registration free-text fields.
 */
@RestController
@RequestMapping("/api/v1/admin/map")
@RequiredArgsConstructor
public class AdminMapController {

    private final ConsentLinkService consentLinkService;
    private final MapConsentService mapConsentService;
    private final LocationVerificationService locationVerificationService;
    private final GeographyMatchingService geographyMatchingService;
    private final GeoImportService geoImportService;

    @PostMapping("/consent-links")
    public ResponseEntity<ConsentLinkCreateResponse> createConsentLink(
            @Valid @RequestBody ConsentLinkCreateRequest request,
            Principal principal) {

        ConsentLinkCreateResponse response = consentLinkService.create(request, actor(principal));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @PostMapping("/consents/{ownerType}/{ownerId}/revoke")
    public ConsentRevokeResponse revoke(
            @PathVariable RegistrantRole ownerType,
            @PathVariable UUID ownerId,
            @Valid @RequestBody ConsentRevokeRequest request,
            Principal principal) {

        MapConsent consent = mapConsentService.revoke(
                ownerType,
                ownerId,
                request.policyVersion(),
                ConsentActorType.ADMIN,
                actor(principal),
                UUID.randomUUID());

        return new ConsentRevokeResponse(
                ownerType,
                ownerId,
                request.scope() == null ? ConsentScope.AGGREGATE : request.scope(),
                consent != null && consent.isAggregateConsent(),
                consent != null ? consent.getAggregateConsentRevokedAt() : null);
    }

    @PatchMapping("/locations/{ownerType}/{ownerId}/verification")
    public LocationVerificationResponse verifyLocation(
            @PathVariable RegistrantRole ownerType,
            @PathVariable UUID ownerId,
            @Valid @RequestBody LocationVerificationRequest request,
            Principal principal) {

        return locationVerificationService.verify(ownerType, ownerId, request, actor(principal));
    }

    @PostMapping("/matches/{ownerType}/{ownerId}")
    public ResponseEntity<Void> matchRegistration(
            @PathVariable RegistrantRole ownerType,
            @PathVariable UUID ownerId,
            @RequestBody GeographyMatchRequest request) {

        geographyMatchingService.match(
                ownerType,
                ownerId,
                request.country(),
                request.state(),
                request.city());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/matches/pending")
    public List<MatchCandidateResponse> pendingMatches() {
        return geographyMatchingService.pendingCandidates().stream()
                .map(AdminMapController::toResponse)
                .toList();
    }

    @PostMapping("/matches/candidates/{candidateId}/review")
    public ResponseEntity<Void> reviewMatch(
            @PathVariable UUID candidateId,
            @RequestBody MatchCandidateReviewRequest request,
            Principal principal) {

        String reviewer = request.reviewer() == null || request.reviewer().isBlank()
                ? actor(principal)
                : request.reviewer();
        geographyMatchingService.reviewCandidate(candidateId, request.approve(), reviewer);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/geography/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public GeoImportService.ImportResult importGeography(
            @RequestParam String provider,
            @RequestParam String dataset,
            @RequestParam String version,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate releaseDate,
            @RequestParam(required = false) String licenseId,
            @RequestParam(required = false) String licenseUrl,
            @RequestParam(required = false) String attribution,
            @RequestParam(required = false) String artifactUrl,
            @RequestParam(required = false) String countryIso2,
            @RequestParam(required = false) String checksumSha256,
            @RequestParam(required = false) String notes,
            @RequestPart("file") MultipartFile file) throws IOException {

        GeoImportService.ImportMetadata metadata = new GeoImportService.ImportMetadata(
                provider,
                dataset,
                version,
                releaseDate,
                licenseId,
                licenseUrl,
                attribution,
                artifactUrl,
                countryIso2,
                checksumSha256,
                notes);

        try (var input = file.getInputStream()) {
            return geoImportService.importGeoJson(metadata, input);
        }
    }

    private static String actor(Principal principal) {
        return principal != null && principal.getName() != null
                ? principal.getName()
                : "admin";
    }

    private static MatchCandidateResponse toResponse(GeoMatchCandidate candidate) {
        return new MatchCandidateResponse(
                candidate.getId(),
                candidate.getOwnerType() == null ? null : candidate.getOwnerType().name(),
                candidate.getOwnerId(),
                candidate.getCountry() == null ? null : candidate.getCountry().getIsoAlpha2(),
                candidate.getState() == null ? null : candidate.getState().getCode(),
                candidate.getPlace() == null ? null : candidate.getPlace().getName(),
                candidate.getConfidence(),
                candidate.getStatus() == null ? null : candidate.getStatus().name(),
                candidate.getSourceText());
    }
}
