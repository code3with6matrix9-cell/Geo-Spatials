package com.remosens.geospatials.service;

import com.remosens.geospatials.dto.ConsentConfirmResponse;
import com.remosens.geospatials.dto.ConsentLinkCreateRequest;
import com.remosens.geospatials.dto.ConsentLinkCreateResponse;
import com.remosens.geospatials.entity.ConsentLinkToken;
import com.remosens.geospatials.enums.ConsentAction;
import com.remosens.geospatials.enums.ConsentScope;
import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.exception.ConsentDeliveryNotConfiguredException;
import com.remosens.geospatials.exception.InvalidConsentTokenException;
import com.remosens.geospatials.repository.ConsentLinkTokenRepository;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConsentLinkServiceTest {

    @Mock
    private ConsentLinkTokenRepository tokenRepository;
    @Mock
    private MapConsentService consentService;
    @Mock
    private MapDomainOwnerValidator ownerValidator;
    @Mock
    private ConsentLinkDeliveryService deliveryService;

    private ConsentLinkService service;
    private final UUID ownerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ConsentLinkService(
                tokenRepository, consentService, ownerValidator, deliveryService);
    }

    @Test
    void manualDeliveryReturnsTheRawTokenOnceAndStoresOnlyItsHash() {
        when(deliveryService.mode()).thenReturn(ConsentLinkDeliveryService.DeliveryMode.MANUAL);
        when(deliveryService.deliver(any(), any(), any(), any())).thenAnswer(invocation ->
                new ConsentLinkDeliveryService.DeliveryResult(
                        ConsentLinkDeliveryService.STATUS_MANUAL_DELIVERY,
                        invocation.getArgument(2)));
        when(tokenRepository.findByOwnerTypeAndOwnerIdAndActionAndRevokedAtIsNullAndUsedAtIsNull(
                RegistrantRole.LEARNER, ownerId, ConsentAction.GRANT_AGGREGATE))
                .thenReturn(List.of());
        when(tokenRepository.save(any(ConsentLinkToken.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ConsentLinkCreateResponse response = service.create(
                new ConsentLinkCreateRequest(
                        RegistrantRole.LEARNER,
                        ownerId,
                        ConsentAction.GRANT_AGGREGATE,
                        "2026-05",
                        15),
                "admin");

        assertNotNull(response.token());
        assertEquals(43, response.token().length());
        assertEquals("MANUAL_DELIVERY", response.deliveryStatus());
        assertTrue(response.expiresAt().isAfter(Instant.now()));

        ArgumentCaptor<ConsentLinkToken> captor = ArgumentCaptor.forClass(ConsentLinkToken.class);
        verify(tokenRepository).save(captor.capture());
        ConsentLinkToken saved = captor.getValue();
        assertEquals(ConsentLinkToken.hashRawToken(response.token()), saved.getTokenHash());
        assertTrue(saved.getTokenHash().matches("[0-9a-f]{64}"));
        assertEquals("2026-05", saved.getPolicyVersion());
    }

    @Test
    void emailDeliveryNeverReturnsTheRawToken() {
        when(deliveryService.mode()).thenReturn(ConsentLinkDeliveryService.DeliveryMode.EMAIL);
        when(deliveryService.deliver(any(), any(), any(), any())).thenReturn(
                new ConsentLinkDeliveryService.DeliveryResult(
                        ConsentLinkDeliveryService.STATUS_EMAIL_SENT, null));
        when(tokenRepository.findByOwnerTypeAndOwnerIdAndActionAndRevokedAtIsNullAndUsedAtIsNull(
                RegistrantRole.LEARNER, ownerId, ConsentAction.GRANT_AGGREGATE))
                .thenReturn(List.of());
        when(tokenRepository.save(any(ConsentLinkToken.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ConsentLinkCreateResponse response = service.create(
                new ConsentLinkCreateRequest(
                        RegistrantRole.LEARNER,
                        ownerId,
                        ConsentAction.GRANT_AGGREGATE,
                        "2026-05",
                        15),
                "admin");

        assertNull(response.token());
        assertEquals("EMAIL_SENT", response.deliveryStatus());
    }

    @Test
    void disabledDeliveryFailsBeforePersistingAToken() {
        when(deliveryService.mode()).thenReturn(ConsentLinkDeliveryService.DeliveryMode.DISABLED);

        assertThrows(ConsentDeliveryNotConfiguredException.class, () -> service.create(
                new ConsentLinkCreateRequest(
                        RegistrantRole.LEARNER,
                        ownerId,
                        ConsentAction.GRANT_AGGREGATE,
                        "2026-05",
                        15),
                "admin"));

        verifyNoInteractions(tokenRepository);
    }

    @Test
    void confirmGrantUsesTheTokenAndMarksItUsed() {
        String raw = "sample-raw-token-value";
        ConsentLinkToken token = token(raw, ConsentAction.GRANT_AGGREGATE, Instant.now().plusSeconds(600));
        when(tokenRepository.findByTokenHash(ConsentLinkToken.hashRawToken(raw)))
                .thenReturn(Optional.of(token));
        when(tokenRepository.save(any(ConsentLinkToken.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ConsentConfirmResponse response = service.confirm(raw, true, UUID.randomUUID());

        assertTrue(response.consent());
        assertEquals(ConsentScope.AGGREGATE, response.scope());
        assertEquals(ConsentAction.GRANT_AGGREGATE, response.action());
        assertNotNull(token.getUsedAt());
        verify(consentService).grant(
                eq(RegistrantRole.LEARNER),
                eq(ownerId),
                eq("2026-05"),
                eq(com.remosens.geospatials.enums.ConsentActorType.SIGNED_LINK_MEMBER),
                eq("token:" + token.getId()),
                any(UUID.class));
    }

    @Test
    void expiredTokenIsRejected() {
        String raw = "expired-raw-token";
        ConsentLinkToken token = token(raw, ConsentAction.GRANT_AGGREGATE, Instant.now().minusSeconds(1));
        when(tokenRepository.findByTokenHash(ConsentLinkToken.hashRawToken(raw)))
                .thenReturn(Optional.of(token));

        assertThrows(InvalidConsentTokenException.class,
                () -> service.confirm(raw, true, UUID.randomUUID()));
    }

    @Test
    void usedTokenIsRejected() {
        String raw = "used-raw-token";
        ConsentLinkToken token = token(raw, ConsentAction.GRANT_AGGREGATE, Instant.now().plusSeconds(600));
        token.use(Instant.now());
        when(tokenRepository.findByTokenHash(ConsentLinkToken.hashRawToken(raw)))
                .thenReturn(Optional.of(token));

        assertThrows(InvalidConsentTokenException.class,
                () -> service.confirm(raw, true, UUID.randomUUID()));
    }

    @Test
    void unknownTokenIsRejected() {
        when(tokenRepository.findByTokenHash(any()))
                .thenReturn(Optional.empty());

        assertThrows(InvalidConsentTokenException.class,
                () -> service.confirm("unknown", true, UUID.randomUUID()));
    }

    @Test
    void policyMustBeAccepted() {
        assertThrows(IllegalArgumentException.class,
                () -> service.confirm("raw", false, UUID.randomUUID()));
    }

    private ConsentLinkToken token(String raw, ConsentAction action, Instant expiresAt) {
        ConsentLinkToken token = new ConsentLinkToken();
        token.setOwnerType(RegistrantRole.LEARNER);
        token.setOwnerId(ownerId);
        token.setAction(action);
        token.setScope(ConsentScope.AGGREGATE);
        token.setTokenHash(ConsentLinkToken.hashRawToken(raw));
        token.setPolicyVersion("2026-05");
        token.setExpiresAt(expiresAt);
        token.setCreatedBy("admin");
        return token;
    }
}
