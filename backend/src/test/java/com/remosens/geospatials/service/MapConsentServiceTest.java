package com.remosens.geospatials.service;

import com.remosens.geospatials.entity.MapConsent;
import com.remosens.geospatials.entity.MapConsentAudit;
import com.remosens.geospatials.enums.AuditConsentAction;
import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.repository.ConsentLinkTokenRepository;
import com.remosens.geospatials.repository.MapConsentAuditRepository;
import com.remosens.geospatials.repository.MapConsentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MapConsentServiceTest {

    @Mock
    private MapConsentRepository consentRepository;
    @Mock
    private MapConsentAuditRepository auditRepository;
    @Mock
    private ConsentLinkTokenRepository tokenRepository;
    @Mock
    private MapDomainOwnerValidator ownerValidator;
    @Mock
    private AggregateCacheService cacheService;

    private MapConsentService service;
    private final UUID ownerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new MapConsentService(
                consentRepository,
                auditRepository,
                tokenRepository,
                ownerValidator,
                cacheService);
    }

    @Test
    void grantCreatesAnOptInAuditAndInvalidatesCache() {
        when(consentRepository.findByOwnerTypeAndOwnerId(RegistrantRole.LEARNER, ownerId))
                .thenReturn(Optional.empty());
        when(consentRepository.save(any(MapConsent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MapConsent result = service.grant(
                RegistrantRole.LEARNER,
                ownerId,
                "2026-05",
                com.remosens.geospatials.enums.ConsentActorType.ADMIN,
                "admin",
                UUID.randomUUID());

        assertTrue(result.isAggregateConsent());
        assertTrue(result.getAggregateConsentGrantedAt() != null);

        ArgumentCaptor<MapConsentAudit> audit = ArgumentCaptor.forClass(MapConsentAudit.class);
        verify(auditRepository).save(audit.capture());
        assertTrue(audit.getValue().isNewValue());
        assertFalse(audit.getValue().isPreviousValue());
        assertTrue(audit.getValue().getAction() == AuditConsentAction.GRANT);
        verify(cacheService).invalidate();
    }

    @Test
    void repeatedGrantWithTheSamePolicyIsIdempotent() {
        MapConsent active = activeConsent("2026-05");
        when(consentRepository.findByOwnerTypeAndOwnerId(RegistrantRole.LEARNER, ownerId))
                .thenReturn(Optional.of(active));

        MapConsent result = service.grant(
                RegistrantRole.LEARNER, ownerId, "2026-05",
                com.remosens.geospatials.enums.ConsentActorType.ADMIN, "admin", UUID.randomUUID());

        assertTrue(result.isAggregateConsent());
        verify(consentRepository, never()).save(any());
        verify(auditRepository, never()).save(any());
    }

    @Test
    void revokeMarksConsentInactiveAndAudits() {
        MapConsent active = activeConsent("2026-05");
        when(consentRepository.findByOwnerTypeAndOwnerId(RegistrantRole.EXPERT, ownerId))
                .thenReturn(Optional.of(active));
        when(consentRepository.save(any(MapConsent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(tokenRepository.findByOwnerTypeAndOwnerIdAndRevokedAtIsNullAndUsedAtIsNull(
                RegistrantRole.EXPERT, ownerId)).thenReturn(List.of());

        MapConsent result = service.revoke(
                RegistrantRole.EXPERT, ownerId, "2026-05",
                com.remosens.geospatials.enums.ConsentActorType.ADMIN, "admin", UUID.randomUUID());

        assertFalse(result.isAggregateConsent());
        assertTrue(result.getAggregateConsentRevokedAt() != null);

        ArgumentCaptor<MapConsentAudit> audit = ArgumentCaptor.forClass(MapConsentAudit.class);
        verify(auditRepository).save(audit.capture());
        assertTrue(audit.getValue().getAction() == AuditConsentAction.REVOKE);
        assertFalse(audit.getValue().isNewValue());
        verify(cacheService).invalidate();
    }

    @Test
    void revokeWithoutActiveConsentDoesNotAudit() {
        when(consentRepository.findByOwnerTypeAndOwnerId(RegistrantRole.PARTNER, ownerId))
                .thenReturn(Optional.empty());

        MapConsent result = service.revoke(
                RegistrantRole.PARTNER, ownerId, "2026-05",
                com.remosens.geospatials.enums.ConsentActorType.ADMIN, "admin", UUID.randomUUID());

        assertTrue(result == null);
        verify(auditRepository, never()).save(any());
        verify(cacheService, never()).invalidate();
    }

    @Test
    void serviceRevocationInvalidatesARealCachedAggregate() {
        AggregateCacheService realCache = new AggregateCacheService(60);
        MapConsentService cachedService = new MapConsentService(
                consentRepository, auditRepository, tokenRepository, ownerValidator, realCache);
        MapConsent active = activeConsent("2026-05");
        when(consentRepository.findByOwnerTypeAndOwnerId(RegistrantRole.LEARNER, ownerId))
                .thenReturn(Optional.of(active));
        when(consentRepository.save(any(MapConsent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(tokenRepository.findByOwnerTypeAndOwnerIdAndRevokedAtIsNullAndUsedAtIsNull(
                RegistrantRole.LEARNER, ownerId)).thenReturn(List.of());

        AtomicInteger loads = new AtomicInteger();
        assertEquals("active", realCache.get("community", () ->
                loads.getAndIncrement() == 0 ? "active" : "revoked"));

        cachedService.revoke(
                RegistrantRole.LEARNER,
                ownerId,
                "2026-05",
                com.remosens.geospatials.enums.ConsentActorType.ADMIN,
                "admin",
                UUID.randomUUID());

        assertEquals("revoked", realCache.get("community", () ->
                loads.getAndIncrement() == 0 ? "active" : "revoked"));
        assertEquals(2, loads.get());
    }

    private MapConsent activeConsent(String policyVersion) {
        MapConsent consent = new MapConsent();
        consent.setOwnerType(RegistrantRole.LEARNER);
        consent.setOwnerId(ownerId);
        consent.grantAggregateConsent(Instant.now(), policyVersion);
        return consent;
    }
}
