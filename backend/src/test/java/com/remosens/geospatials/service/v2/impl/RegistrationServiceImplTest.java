package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.dto.v2.request.RegistrationRequest;
import com.remosens.geospatials.enums.v2.AccountType;
import com.remosens.geospatials.exception.v2.DuplicateResourceException;
import com.remosens.geospatials.exception.v2.EmailDeliveryException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceImplTest {

    @Mock
    private VerificationTransactionService transactionService;

    @Mock
    private VerificationEmailDispatcher emailDispatcher;

    @Test
    void registrationDelegatesAsynchronouslyWithoutSendingInsideRequest() {
        RegistrationRequest request = request("person@example.com");
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(false);
        when(transactionService.registerUser(request)).thenReturn(true);
        RegistrationServiceImpl service = new RegistrationServiceImpl(
                transactionService,
                emailDispatcher
        );

        service.registerUser(request);

        verify(transactionService).registerUser(request);
        verify(emailDispatcher, never()).deliverVerificationOtp(any(), any());
    }

    @Test
    void existingAccountUsesSameSuccessfulPathWithoutSendingOrConflict() {
        RegistrationRequest request = request("existing@example.com");
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(false);
        when(transactionService.registerUser(request)).thenReturn(false);
        RegistrationServiceImpl service = new RegistrationServiceImpl(
                transactionService,
                emailDispatcher
        );

        service.registerUser(request);

        verify(transactionService).registerUser(request);
        verify(emailDispatcher, never()).deliverVerificationOtp(any(), any());
    }

    @Test
    void concurrentDuplicateRaceIsAcceptedWithoutLeakingConflictOrSending() {
        RegistrationRequest request = request("race@example.com");
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(false);
        when(transactionService.registerUser(request)).thenThrow(
                new DuplicateResourceException("duplicate")
        );
        RegistrationServiceImpl service = new RegistrationServiceImpl(
                transactionService,
                emailDispatcher
        );

        service.registerUser(request);

        verify(transactionService).registerUser(request);
        verify(emailDispatcher, never()).deliverVerificationOtp(any(), any());
    }

    @Test
    void disabledDeliveryReturnsUniform503BeforeAnyTransactionWork() {
        RegistrationRequest request = request("person@example.com");
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(true);
        RegistrationServiceImpl service = new RegistrationServiceImpl(
                transactionService,
                emailDispatcher
        );

        EmailDeliveryException exception = assertThrows(
                EmailDeliveryException.class,
                () -> service.registerUser(request)
        );

        assertThrowsMessage(exception);
        verifyNoInteractions(transactionService);
        verify(emailDispatcher, never()).deliverVerificationOtp(any(), any());
    }

    private static void assertThrowsMessage(EmailDeliveryException exception) {
        org.junit.jupiter.api.Assertions.assertEquals(
                "Unable to deliver email at this time",
                exception.getMessage()
        );
    }

    private static RegistrationRequest request(String email) {
        return new RegistrationRequest(
                "Test Person",
                email,
                "test-password-123",
                "+919876543210",
                AccountType.LEARNER
        );
    }
}
