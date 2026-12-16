package com.remosens.geospatials.service;

import com.remosens.geospatials.dto.ConsentConfirmResponse;
import com.remosens.geospatials.dto.ConsentLinkCreateRequest;
import com.remosens.geospatials.dto.ConsentLinkCreateResponse;
import com.remosens.geospatials.entity.ConsentLinkToken;
import com.remosens.geospatials.enums.ConsentAction;
import com.remosens.geospatials.enums.ConsentActorType;
import com.remosens.geospatials.enums.ConsentScope;
import com.remosens.geospatials.exception.ConsentDeliveryNotConfiguredException;
import com.remosens.geospatials.exception.InvalidConsentTokenException;
import com.remosens.geospatials.repository.ConsentLinkTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * One-time consent links. Only the SHA-256 hash is stored. In the production email path
 * the raw 256-bit token is handed to the configured email sender and is never returned
 * to the administrator or logged. A default-off manual mode exists only for explicitly
 * authorized non-production operation.
 */
@Service
@RequiredArgsConstructor
public class ConsentLinkService {

    private static final int TOKEN_BYTES = 32;
    private static final int DEFAULT_EXPIRY_MINUTES = 30;

    private final ConsentLinkTokenRepository tokenRepository;
    private final MapConsentService consentService;
    private final MapDomainOwnerValidator ownerValidator;
    private final ConsentLinkDeliveryService deliveryService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Transactional
    public ConsentLinkCreateResponse create(ConsentLinkCreateRequest request, String createdBy) {
        ownerValidator.requireExistingOwner(request.ownerType(), request.ownerId());

        if (request.action() != ConsentAction.GRANT_AGGREGATE
                && request.action() != ConsentAction.REVOKE_AGGREGATE) {
            throw new IllegalArgumentException("Unsupported consent action");
        }

        // Fail before persisting an unusable token when no delivery path exists.
        ConsentLinkDeliveryService.DeliveryMode deliveryMode = deliveryService.mode();
        if (deliveryMode == ConsentLinkDeliveryService.DeliveryMode.DISABLED) {
            throw new ConsentDeliveryNotConfiguredException();
        }

        int minutes = request.expiresInMinutes() == null
                ? DEFAULT_EXPIRY_MINUTES
                : request.expiresInMinutes();

        revokeExistingTokens(request.ownerType(), request.ownerId(), request.action());

        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        ConsentLinkToken token = new ConsentLinkToken();
        token.setOwnerType(request.ownerType());
        token.setOwnerId(request.ownerId());
        token.setAction(request.action());
        token.setScope(ConsentScope.AGGREGATE);
        token.setTokenHash(ConsentLinkToken.hashRawToken(rawToken));
        token.setPolicyVersion(request.policyVersion().trim());
        token.setExpiresAt(Instant.now().plusSeconds(minutes * 60L));
        token.setCreatedBy(createdBy);
        ConsentLinkToken saved = tokenRepository.save(token);

        ConsentLinkDeliveryService.DeliveryResult delivery = deliveryService.deliver(
                saved.getOwnerType(),
                saved.getOwnerId(),
                rawToken,
                saved.getExpiresAt());

        return new ConsentLinkCreateResponse(
                saved.getId(),
                saved.getOwnerType(),
                saved.getOwnerId(),
                saved.getAction(),
                saved.getScope(),
                saved.getExpiresAt(),
                delivery.rawTokenForManualDelivery(),
                delivery.status());
    }

    @Transactional
    public ConsentConfirmResponse confirm(String rawToken, boolean policyAccepted, UUID correlationId) {
        if (!policyAccepted) {
            throw new IllegalArgumentException("The privacy policy must be accepted to continue.");
        }

        String hash = ConsentLinkToken.hashRawToken(rawToken);
        ConsentLinkToken token = tokenRepository.findByTokenHash(hash)
                .orElseThrow(InvalidConsentTokenException::new);

        Instant now = Instant.now();
        if (!token.isUsableAt(now)) {
            throw new InvalidConsentTokenException();
        }

        try {
            ownerValidator.requireExistingOwner(token.getOwnerType(), token.getOwnerId());
        } catch (IllegalArgumentException ex) {
            throw new InvalidConsentTokenException();
        }

        String actorIdentifier = "token:" + token.getId();
        boolean consent;
        if (token.getAction() == ConsentAction.GRANT_AGGREGATE) {
            consentService.grant(
                    token.getOwnerType(),
                    token.getOwnerId(),
                    token.getPolicyVersion(),
                    ConsentActorType.SIGNED_LINK_MEMBER,
                    actorIdentifier,
                    correlationId);
            consent = true;
        } else {
            consentService.revoke(
                    token.getOwnerType(),
                    token.getOwnerId(),
                    token.getPolicyVersion(),
                    ConsentActorType.SIGNED_LINK_MEMBER,
                    actorIdentifier,
                    correlationId);
            consent = consentService.isAggregateConsentActive(token.getOwnerType(), token.getOwnerId());
        }

        token.use(now);
        tokenRepository.save(token);

        return new ConsentConfirmResponse(token.getScope(), token.getAction(), consent, now);
    }

    private void revokeExistingTokens(
            com.remosens.geospatials.enums.RegistrantRole ownerType,
            UUID ownerId,
            ConsentAction action) {

        List<ConsentLinkToken> active =
                tokenRepository.findByOwnerTypeAndOwnerIdAndActionAndRevokedAtIsNullAndUsedAtIsNull(
                        ownerType, ownerId, action);
        Instant now = Instant.now();
        for (ConsentLinkToken token : active) {
            token.revoke(now);
        }
        tokenRepository.saveAll(active);
    }
}
