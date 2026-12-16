package com.remosens.geospatials.entity;

import com.remosens.geospatials.enums.ConsentAction;
import com.remosens.geospatials.enums.ConsentScope;
import com.remosens.geospatials.enums.RegistrantRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(
        name = "consent_link_tokens",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_consent_link_token_hash",
                columnNames = "token_hash"
        )
)
public class ConsentLinkToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 30)
    private RegistrantRole ownerType;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ConsentAction action;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ConsentScope scope = ConsentScope.AGGREGATE;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "policy_version", nullable = false, length = 80)
    private String policyVersion;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "created_by", nullable = false, length = 120)
    private String createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    @PreUpdate
    public void validateTokenState() {
        if (ownerType == null || ownerId == null || action == null || createdBy == null) {
            throw new IllegalStateException("Consent token requires owner, action and creator");
        }
        if (scope != ConsentScope.AGGREGATE) {
            throw new IllegalStateException("Phase 1 consent token scope must be AGGREGATE");
        }
        if (action == ConsentAction.GRANT_AGGREGATE
                || action == ConsentAction.REVOKE_AGGREGATE) {
            // Both approved Phase 1 actions are aggregate-scoped.
        } else {
            throw new IllegalStateException("Unsupported Phase 1 consent action");
        }
        if (tokenHash == null || !tokenHash.matches("[0-9a-f]{64}")) {
            throw new IllegalStateException("Consent token hash must be a 64-character lowercase SHA-256 hash");
        }
        if (policyVersion == null || policyVersion.isBlank()) {
            throw new IllegalStateException("Consent token policy version is required");
        }
        if (expiresAt == null) {
            throw new IllegalStateException("Consent token expiry is required");
        }
        if (usedAt != null && revokedAt != null) {
            throw new IllegalStateException("Consent token cannot be both used and revoked");
        }
    }

    public boolean isUsableAt(Instant now) {
        return now != null
                && usedAt == null
                && revokedAt == null
                && expiresAt.isAfter(now);
    }

    public void use(Instant usedAt) {
        if (usedAt == null) {
            throw new IllegalArgumentException("Token use timestamp is required");
        }
        if (this.usedAt != null) {
            throw new IllegalStateException("Consent token has already been used");
        }
        if (revokedAt != null) {
            throw new IllegalStateException("Consent token has been revoked");
        }
        if (!expiresAt.isAfter(usedAt)) {
            throw new IllegalStateException("Consent token has expired");
        }
        this.usedAt = usedAt;
    }

    public void revoke(Instant revokedAt) {
        if (revokedAt == null) {
            throw new IllegalArgumentException("Token revocation timestamp is required");
        }
        if (usedAt != null) {
            throw new IllegalStateException("A used consent token cannot be revoked");
        }
        if (this.revokedAt == null) {
            this.revokedAt = revokedAt;
        }
    }

    public static String hashRawToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("Raw consent token is required");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
