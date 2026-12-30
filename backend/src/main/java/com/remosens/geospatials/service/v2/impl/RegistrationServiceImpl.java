package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.dto.v2.request.RegistrationRequest;
import com.remosens.geospatials.exception.v2.DuplicateResourceException;
import com.remosens.geospatials.exception.v2.EmailDeliveryException;
import com.remosens.geospatials.service.v2.RegistrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RegistrationServiceImpl implements RegistrationService {

    private final VerificationTransactionService transactionService;
    private final VerificationEmailDispatcher emailDispatcher;

    @Override
    public void registerUser(RegistrationRequest request) {
        // Disabled delivery returns the same 503 for every address before any
        // account lookup or write. No delivery is claimed.
        if (emailDispatcher.isDeliveryDisabled()) {
            throw new EmailDeliveryException();
        }

        try {
            transactionService.registerUser(request);
        } catch (DuplicateResourceException duplicateRace) {
            // Concurrent registration of the same normalized email accepts the
            // request identically to an existing account instead of exposing a
            // conflict. Delivery, if applicable, remains asynchronous.
        }
    }
}
