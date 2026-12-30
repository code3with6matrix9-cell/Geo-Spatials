package com.remosens.geospatials.entity;

import com.remosens.geospatials.enums.AuditConsentAction;
import com.remosens.geospatials.enums.ConsentActorType;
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
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "map_consent_audit")
public class MapConsentAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 30)
    private RegistrantRole ownerType;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AuditConsentAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_type", nullable = false, length = 30)
    private ConsentActorType actorType;

    @Column(name = "actor_identifier", length = 120)
    private String actorIdentifier;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ConsentScope scope = ConsentScope.AGGREGATE;

    @Column(name = "previous_value", nullable = false)
    private boolean previousValue;

    @Column(name = "new_value", nullable = false)
    private boolean newValue;

    @Column(name = "policy_version", length = 80)
    private String policyVersion;

    @Column(name = "correlation_id")
    private UUID correlationId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void validateAuditRecord() {
        if (ownerType == null || ownerId == null || action == null || actorType == null) {
            throw new IllegalStateException("Audit record requires owner, action and actor");
        }
        if (scope != ConsentScope.AGGREGATE) {
            throw new IllegalStateException("Phase 1 audit scope must be AGGREGATE");
        }
    }

    @PreUpdate
    public void preventAuditModification() {
        throw new IllegalStateException("Consent audit records are append-only");
    }
}
