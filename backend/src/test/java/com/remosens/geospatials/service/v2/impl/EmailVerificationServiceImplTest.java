package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.dto.v2.request.EmailVerificationRequest;
import com.remosens.geospatials.dto.v2.request.ResendVerificationRequest;
import com.remosens.geospatials.dto.v2.response.VerificationResponse;
import com.remosens.geospatials.exception.v2.EmailDeliveryException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceImplTest {

    @Mock
    private VerificationTransactionService transactionService;

    @Mock
    private VerificationEmailDispatcher emailDispatcher;

    @Test
    void verifySuccessNormalizesInputAndReturnsVerifiedResponseWithoutSecrets() {
        when(transactionService.verifyEmail("person@example.com", "123456"))
                .thenReturn(
                        VerificationTransactionService.VerificationOutcome
                                .success("person@example.com")
                );
        EmailVerificationServiceImpl service = new EmailVerificationServiceImpl(
                transactionService,
                emailDispatcher
        );

        VerificationResponse response = service.verifyEmail(
                new EmailVerificationRequest(
                        " Person@Example.COM ",
                        " 123456 "
                )
        );

        assertEquals("person@example.com", response.email());
        assertTrue(response.emailVerified());
        assertFalse(response.toString().contains("123456"));
        verify(transactionService).verifyEmail(
                "person@example.com",
                "123456"
        );
        verifyNoInteractions(emailDispatcher);
    }

    @Test
    void verifyFailureReturnsGenericIllegalArgumentNotAccountDetails() {
        when(transactionService.verifyEmail("person@example.com", "123456"))
                .thenReturn(
                        VerificationTransactionService.VerificationOutcome
                                .invalid()
                );
        EmailVerificationServiceImpl service = new EmailVerificationServiceImpl(
                transactionService,
                emailDispatcher
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.verifyEmail(
                        new EmailVerificationRequest(
                                "person@example.com",
                                "123456"
                        )
                )
        );

        assertEquals(
                "Invalid or expired verification code",
                exception.getMessage()
        );
        verifyNoInteractions(emailDispatcher);
    }

    @Test
    void malformedOtpIsRejectedBeforeTransaction() {
        EmailVerificationServiceImpl service = new EmailVerificationServiceImpl(
                transactionService,
                emailDispatcher
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.verifyEmail(
                        new EmailVerificationRequest(
                                "person@example.com",
                                "12345"
                        )
                )
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> service.verifyEmail(
                        new EmailVerificationRequest(
                                "person@example.com",
                                "abcdef"
                        )
                )
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> service.verifyEmail(
                        new EmailVerificationRequest(
                                " ",
                                "123456"
                        )
                )
        );

        verifyNoInteractions(transactionService);
        verifyNoInteractions(emailDispatcher);
    }

    @Test
    void resendEnqueuesAsynchronouslyAndReturnsGenericAcceptedResponse() {
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(false);
        when(transactionService.prepareResend("person@example.com"))
                .thenReturn(true);
        EmailVerificationServiceImpl service = new EmailVerificationServiceImpl(
                transactionService,
                emailDispatcher
        );

        VerificationResponse response = service.resendVerification(
                new ResendVerificationRequest(" Person@Example.COM ")
        );

        assertEquals("person@example.com", response.email());
        assertFalse(response.emailVerified());
        verify(transactionService).prepareResend("person@example.com");
        verify(emailDispatcher, never()).deliverVerificationOtp(any(), any());
    }

    @Test
    void resendResponseIsIdenticalForUnknownVerifiedThrottledAndEligibleAccounts() {
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(false);
        when(transactionService.prepareResend("person@example.com"))
                .thenReturn(false);
        EmailVerificationServiceImpl service = new EmailVerificationServiceImpl(
                transactionService,
                emailDispatcher
        );

        VerificationResponse noAccount = service.resendVerification(
                new ResendVerificationRequest("person@example.com")
        );
        VerificationResponse eligible = service.resendVerification(
                new ResendVerificationRequest("person@example.com")
        );

        assertEquals(noAccount, eligible);
        assertEquals("person@example.com", noAccount.email());
        assertFalse(noAccount.emailVerified());
        verify(emailDispatcher, never()).deliverVerificationOtp(any(), any());
    }

    @Test
    void resendWhenDeliveryDisabledReturnsUniform503BeforeAccountLookup() {
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(true);
        EmailVerificationServiceImpl service = new EmailVerificationServiceImpl(
                transactionService,
                emailDispatcher
        );

        EmailDeliveryException exception = assertThrows(
                EmailDeliveryException.class,
                () -> service.resendVerification(
                        new ResendVerificationRequest("someone@example.com")
                )
        );

        assertEquals("Unable to deliver email at this time", exception.getMessage());
        verifyNoInteractions(transactionService);
        verify(emailDispatcher, never()).deliverVerificationOtp(any(), any());
    }

    @Test
    void concurrentVerificationCallsAllowOnlyOneSuccessfulOutcome() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        when(transactionService.verifyEmail("person@example.com", "123456"))
                .thenAnswer(invocation -> {
                    if (attempts.getAndIncrement() == 0) {
                        return VerificationTransactionService.VerificationOutcome
                                .success("person@example.com");
                    }
                    return VerificationTransactionService.VerificationOutcome
                            .invalid();
                });
        EmailVerificationServiceImpl service = new EmailVerificationServiceImpl(
                transactionService,
                emailDispatcher
        );
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = executor.submit(() -> {
                start.await();
                try {
                    service.verifyEmail(new EmailVerificationRequest(
                            "person@example.com",
                            "123456"
                    ));
                    return true;
                } catch (IllegalArgumentException exception) {
                    return false;
                }
            });
            Future<Boolean> second = executor.submit(() -> {
                start.await();
                try {
                    service.verifyEmail(new EmailVerificationRequest(
                            "person@example.com",
                            "123456"
                    ));
                    return true;
                } catch (IllegalArgumentException exception) {
                    return false;
                }
            });

            start.countDown();
            int successes = (first.get(5, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(5, TimeUnit.SECONDS) ? 1 : 0);

            assertEquals(1, successes);
            assertEquals(2, attempts.get());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentResendCallsBothReturnGenericResponseAndOnlyDelegateToTransaction()
            throws Exception {
        when(emailDispatcher.isDeliveryDisabled()).thenReturn(false);
        when(transactionService.prepareResend("person@example.com"))
                .thenReturn(true, false);
        EmailVerificationServiceImpl service = new EmailVerificationServiceImpl(
                transactionService,
                emailDispatcher
        );
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<VerificationResponse> first = executor.submit(() -> {
                await(start);
                return service.resendVerification(
                        new ResendVerificationRequest("person@example.com")
                );
            });
            Future<VerificationResponse> second = executor.submit(() -> {
                await(start);
                return service.resendVerification(
                        new ResendVerificationRequest("person@example.com")
                );
            });

            start.countDown();
            VerificationResponse firstResponse = first.get(5, TimeUnit.SECONDS);
            VerificationResponse secondResponse = second.get(5, TimeUnit.SECONDS);

            assertEquals(firstResponse, secondResponse);
            verify(transactionService, times(2))
                    .prepareResend("person@example.com");
            verify(emailDispatcher, never())
                    .deliverVerificationOtp(any(), any());
        } finally {
            executor.shutdownNow();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while awaiting test start");
        }
    }
}
