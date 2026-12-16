package com.remosens.geospatials.service;

import com.remosens.geospatials.entity.ConsentLinkToken;
import com.remosens.geospatials.entity.MapConsent;
import com.remosens.geospatials.entity.MapConsentAudit;
import com.remosens.geospatials.enums.AuditConsentAction;
import com.remosens.geospatials.enums.ConsentActorType;
import com.remosens.geospatials.enums.ConsentScope;
import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.repository.ConsentLinkTokenRepository;
import com.remosens.geospatials.repository.MapConsentAuditRepository;
import com.remosens.geospatials.repository.MapConsentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Aggregate consent lifecycle. Consent is opt-in, audited, and independent of
 * location visibility and location verification.
 */
@Service
@RequiredArgsConstructor
public class MapConsentService {

    private final MapConsentRepository consentRepository;
    private final MapConsentAuditRepository auditRepository;
    private final ConsentLinkTokenRepository tokenRepository;
    private final MapDomainOwnerValidator ownerValidator;
    private final AggregateCacheService cacheService;

    @Transactional
    public MapConsent grant(
            RegistrantRole ownerType,
            UUID ownerId,
            String policyVersion,
            ConsentActorType actorType,
            String actorIdentifier,
            UUID correlationId) {

        ownerValidator.requireExistingOwner(ownerType, ownerId);
        MapConsent consent = consentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId)
                .orElseGet(() -> newConsent(ownerType, ownerId));

        boolean previous = consent.isAggregateConsent();
        if (previous && policyVersion != null && policyVersion.equals(consent.getPolicyVersion())) {
            return consent;
        }

        consent.grantAggregateConsent(Instant.now(), policyVersion);
        MapConsent saved = consentRepository.save(consent);
        audit(saved, AuditConsentAction.GRANT, actorType, actorIdentifier, previous, true,
                policyVersion, correlationId);
        cacheService.invalidate();
        return saved;
    }

    @Transactional
    public MapConsent revoke(
            RegistrantRole ownerType,
            UUID ownerId,
            String policyVersion,
            ConsentActorType actorType,
            String actorIdentifier,
            UUID correlationId) {

        ownerValidator.requireExistingOwner(ownerType, ownerId);
        Optional<MapConsent> existing = consentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId);
        if (existing.isEmpty() || !existing.get().isAggregateConsent()) {
            return existing.orElse(null);
        }

        MapConsent consent = existing.get();
        consent.revokeAggregateConsent(Instant.now());
        MapConsent saved = consentRepository.save(consent);

        revokeOutstandingTokens(ownerType, ownerId);
        audit(saved, AuditConsentAction.REVOKE, actorType, actorIdentifier, true, false,
                policyVersion, correlationId);
        cacheService.invalidate();
        return saved;
    }

    @Transactional(readOnly = true)
    public Optional<MapConsent> find(RegistrantRole ownerType, UUID ownerId) {
        return consentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId);
    }

    @Transactional(readOnly = true)
    public boolean isAggregateConsentActive(RegistrantRole ownerType, UUID ownerId) {
        return consentRepository.findByOwnerTypeAndOwnerId(ownerType, ownerId)
                .map(MapConsent::isAggregateConsent)
                .orElse(false);
    }

    @Transactional
    public void ensureConsentRecord(RegistrantRole ownerType, UUID ownerId) {
        if (!consentRepository.existsByOwnerTypeAndOwnerId(ownerType, ownerId)) {
            consentRepository.save(newConsent(ownerType, ownerId));
        }
    }

    private MapConsent newConsent(RegistrantRole ownerType, UUID ownerId) {
        MapConsent consent = new MapConsent();
        consent.setOwnerType(ownerType);
        consent.setOwnerId(ownerId);
        consent.setAggregateConsent(false);
        return consent;
    }

    private void revokeOutstandingTokens(RegistrantRole ownerType, UUID ownerId) {
        List<ConsentLinkToken> active =
                tokenRepository.findByOwnerTypeAndOwnerIdAndRevokedAtIsNullAndUsedAtIsNull(
                        ownerType, ownerId);
        Instant now = Instant.now();
        for (ConsentLinkToken token : active) {
            token.revoke(now);
        }
        tokenRepository.saveAll(active);
    }

    private void audit(
            MapConsent consent,
            AuditConsentAction action,
            ConsentActorType actorType,
            String actorIdentifier,
            boolean previous,
            boolean next,
            String policyVersion,
            UUID correlationId) {

        MapConsentAudit audit = new MapConsentAudit();
        audit.setOwnerType(consent.getOwnerType());
        audit.setOwnerId(consent.getOwnerId());
        audit.setAction(action);
        audit.setActorType(actorType);
        audit.setActorIdentifier(actorIdentifier);
        audit.setScope(ConsentScope.AGGREGATE);
        audit.setPreviousValue(previous);
        audit.setNewValue(next);
        audit.setPolicyVersion(policyVersion);
        audit.setCorrelationId(correlationId);
        auditRepository.save(audit);
    }
}
