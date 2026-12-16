package com.remosens.geospatials.entity;

import com.remosens.geospatials.enums.ConsentAction;
import com.remosens.geospatials.enums.ConsentScope;
import com.remosens.geospatials.enums.RegistrantRole;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsentLinkTokenTest {

    @Test
    void storesSha256HashInsteadOfRawToken() {
        ConsentLinkToken token = usableToken();
        String rawToken = "raw-secret-token";

        token.setTokenHash(ConsentLinkToken.hashRawToken(rawToken));

        assertEquals(64, token.getTokenHash().length());
        assertNotEquals(rawToken, token.getTokenHash());
    }

    @Test
    void rejectsExpiredUsedAndRevokedTokens() {
        ConsentLinkToken expired = usableToken();
        expired.setExpiresAt(Instant.parse("2026-12-14T00:00:00Z"));
        assertFalse(expired.isUsableAt(Instant.parse("2026-12-15T00:00:00Z")));

        ConsentLinkToken used = usableToken();
        used.use(Instant.parse("2026-12-15T00:10:00Z"));
        assertFalse(used.isUsableAt(Instant.parse("2026-12-15T00:11:00Z")));

        ConsentLinkToken revoked = usableToken();
        revoked.revoke(Instant.parse("2026-12-15T00:10:00Z"));
        assertFalse(revoked.isUsableAt(Instant.parse("2026-12-15T00:11:00Z")));
    }

    @Test
    void rejectsReuseAndRevocationAfterUse() {
        ConsentLinkToken token = usableToken();
        token.use(Instant.parse("2026-12-15T00:10:00Z"));

        assertThrows(IllegalStateException.class,
                () -> token.use(Instant.parse("2026-12-15T00:11:00Z")));
        assertThrows(IllegalStateException.class,
                () -> token.revoke(Instant.parse("2026-12-15T00:12:00Z")));
    }

    @Test
    void onlyAggregateActionsAndScopeAreAllowed() {
        ConsentLinkToken token = usableToken();
        token.validateTokenState();

        assertEquals(ConsentScope.AGGREGATE, token.getScope());
        assertTrue(token.getAction() == ConsentAction.GRANT_AGGREGATE
                || token.getAction() == ConsentAction.REVOKE_AGGREGATE);
    }

    private static ConsentLinkToken usableToken() {
        ConsentLinkToken token = new ConsentLinkToken();
        token.setOwnerType(RegistrantRole.LEARNER);
        token.setOwnerId(UUID.randomUUID());
        token.setAction(ConsentAction.GRANT_AGGREGATE);
        token.setScope(ConsentScope.AGGREGATE);
        token.setTokenHash(ConsentLinkToken.hashRawToken(UUID.randomUUID().toString()));
        token.setPolicyVersion("hybrid-map-aggregate-v1");
        token.setExpiresAt(Instant.parse("2026-12-15T01:00:00Z"));
        token.setCreatedBy("admin");
        return token;
    }
}
