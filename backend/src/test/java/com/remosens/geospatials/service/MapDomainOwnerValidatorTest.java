package com.remosens.geospatials.service;

import com.remosens.geospatials.enums.RegistrantRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MapDomainOwnerValidatorTest {

    @Mock
    LocationOwnerValidator locationOwnerValidator;

    @InjectMocks
    MapDomainOwnerValidator validator;

    @Test
    void delegatesOwnerValidationForEverySupportedRole() {
        for (RegistrantRole role : RegistrantRole.values()) {
            UUID ownerId = UUID.randomUUID();
            when(locationOwnerValidator.exists(role, ownerId)).thenReturn(true);

            assertTrue(validator.exists(role, ownerId));
            verify(locationOwnerValidator).exists(role, ownerId);
        }
    }
}
