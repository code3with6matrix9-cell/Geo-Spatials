package com.remosens.geospatials.entity;

import com.remosens.geospatials.enums.AuditConsentAction;
import com.remosens.geospatials.enums.ConsentActorType;
import com.remosens.geospatials.enums.ConsentScope;
import com.remosens.geospatials.enums.RegistrantRole;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;

class MapConsentAuditTest {

    @Test
    void auditRecordIsPreservedAndCannotBeUpdated() {
        MapConsentAudit audit = new MapConsentAudit();
        audit.setOwnerType(RegistrantRole.PARTNER);
        audit.setOwnerId(UUID.randomUUID());
        audit.setAction(AuditConsentAction.GRANT);
        audit.setActorType(ConsentActorType.ADMIN);
        audit.setScope(ConsentScope.AGGREGATE);
        audit.setPreviousValue(false);
        audit.setNewValue(true);

        audit.validateAuditRecord();

        assertThrows(IllegalStateException.class, audit::preventAuditModification);
    }
}
