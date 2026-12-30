package com.remosens.geospatials.service.v2.impl;

import com.remosens.geospatials.email.v2.EmailService;
import com.remosens.geospatials.email.v2.VerificationEmailContentBuilder;
import com.remosens.geospatials.exception.v2.EmailDeliveryException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class VerificationEmailDispatcherTest {

    @Mock
    private EmailService emailService;

    private final VerificationEmailContentBuilder contentBuilder =
            new VerificationEmailContentBuilder();

    @Test
    void sendsOtpEmailThroughEmailService() {
        VerificationEmailDispatcher dispatcher = new VerificationEmailDispatcher(
                emailService,
                contentBuilder
        );

        dispatcher.deliverVerificationOtp("person@example.com", "123456");

        ArgumentCaptor<String> subjectCaptor =
                ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> bodyCaptor =
                ArgumentCaptor.forClass(String.class);
        verify(emailService).sendEmail(
                eq("person@example.com"),
                subjectCaptor.capture(),
                bodyCaptor.capture()
        );
        assertTrue(subjectCaptor.getValue().contains("GeoSPATIALS"));
        assertTrue(bodyCaptor.getValue().contains("123456"));
        assertTrue(bodyCaptor.getValue().contains("10 minutes"));
        assertTrue(bodyCaptor.getValue().contains("Never share this code"));
    }

    @Test
    void deliveryFailureRethrowsSafeCauseLessException() {
        VerificationEmailDispatcher dispatcher = new VerificationEmailDispatcher(
                emailService,
                contentBuilder
        );
        doThrow(new EmailDeliveryException()).when(emailService)
                .sendEmail(anyString(), anyString(), anyString());

        EmailDeliveryException exception = assertThrows(
                EmailDeliveryException.class,
                () -> dispatcher.deliverVerificationOtp(
                        "person@example.com",
                        "123456"
                )
        );

        assertEquals("Unable to deliver email at this time", exception.getMessage());
        assertNull(exception.getCause());
    }

    @Test
    void unexpectedEmailServiceFailureIsSanitized() {
        VerificationEmailDispatcher dispatcher = new VerificationEmailDispatcher(
                emailService,
                contentBuilder
        );
        doThrow(new IllegalStateException(
                "recipient person@example.com code 123456 body content"
        )).when(emailService).sendEmail(anyString(), anyString(), anyString());

        EmailDeliveryException exception = assertThrows(
                EmailDeliveryException.class,
                () -> dispatcher.deliverVerificationOtp(
                        "person@example.com",
                        "123456"
                )
        );

        assertEquals("Unable to deliver email at this time", exception.getMessage());
        assertNull(exception.getCause());
        assertFalse(exception.getMessage().contains("123456"));
        assertFalse(exception.getMessage().contains("person@example.com"));
    }
}
