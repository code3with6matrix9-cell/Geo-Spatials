package com.remosens.geospatials.service;

import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.exception.ConsentDeliveryException;
import com.remosens.geospatials.exception.ConsentDeliveryNotConfiguredException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConsentLinkDeliveryServiceTest {

    @Mock
    private ObjectProvider<EmailSender> senderProvider;
    @Mock
    private EmailSender emailSender;
    @Mock
    private ConsentRecipientResolver recipientResolver;

    private ConsentLinkDeliveryService service;
    private final UUID ownerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ConsentLinkDeliveryService(senderProvider, recipientResolver);
        ReflectionTestUtils.setField(service, "emailEnabled", true);
        ReflectionTestUtils.setField(service, "allowManualDelivery", false);
        ReflectionTestUtils.setField(service, "publicBaseUrl", "https://www.example.org");
        ReflectionTestUtils.setField(service, "fromAddress", "consent@example.org");
        ReflectionTestUtils.setField(service, "subject", "Consent link");
    }

    @Test
    void configuredEmailSenderSendsLinkAndNeverReturnsTheToken() {
        when(senderProvider.getIfAvailable()).thenReturn(emailSender);
        when(emailSender.isConfigured()).thenReturn(true);
        when(recipientResolver.emailFor(RegistrantRole.LEARNER, ownerId))
                .thenReturn("member@example.org");

        ConsentLinkDeliveryService.DeliveryResult result = service.deliver(
                RegistrantRole.LEARNER, ownerId, "raw-token", Instant.now().plusSeconds(900));

        assertEquals(ConsentLinkDeliveryService.STATUS_EMAIL_SENT, result.status());
        assertNull(result.rawTokenForManualDelivery());

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender).send(captor.capture());
        assertEquals("member@example.org", captor.getValue().to());
        assertTrue(captor.getValue().body().contains("raw-token"));
        assertTrue(captor.getValue().body().contains("https://www.example.org/consent?token=raw-token"));
    }

    @Test
    void unconfiguredEmailFailsClosedInsteadOfReturningTheToken() {
        when(senderProvider.getIfAvailable()).thenReturn(emailSender);
        when(emailSender.isConfigured()).thenReturn(false);

        assertEquals(ConsentLinkDeliveryService.DeliveryMode.DISABLED, service.mode());
        assertThrows(ConsentDeliveryNotConfiguredException.class,
                () -> service.deliver(RegistrantRole.LEARNER, ownerId, "raw-token", Instant.now()));
        verify(recipientResolver, never()).emailFor(any(), any());
    }

    @Test
    void manualModeIsAnExplicitOptInThatReturnsTheTokenOnce() {
        ReflectionTestUtils.setField(service, "emailEnabled", false);
        ReflectionTestUtils.setField(service, "allowManualDelivery", true);

        ConsentLinkDeliveryService.DeliveryResult result = service.deliver(
                RegistrantRole.LEARNER, ownerId, "raw-token", Instant.now());

        assertEquals(ConsentLinkDeliveryService.STATUS_MANUAL_DELIVERY, result.status());
        assertEquals("raw-token", result.rawTokenForManualDelivery());
        verify(emailSender, never()).send(any());
    }

    @Test
    void providerFailureDoesNotEchoTokenOrRecipient() {
        when(senderProvider.getIfAvailable()).thenReturn(emailSender);
        when(emailSender.isConfigured()).thenReturn(true);
        when(recipientResolver.emailFor(RegistrantRole.LEARNER, ownerId))
                .thenReturn("member@example.org");
        org.mockito.Mockito.doThrow(new IllegalStateException("smtp raw-token member@example.org"))
                .when(emailSender).send(any());

        ConsentDeliveryException exception = assertThrows(ConsentDeliveryException.class,
                () -> service.deliver(
                        RegistrantRole.LEARNER, ownerId, "raw-token", Instant.now()));

        assertFalse(exception.getMessage().contains("raw-token"));
        assertFalse(exception.getMessage().contains("member@example.org"));
    }

    @Test
    void missingBaseUrlFailsClosedWhenEmailIsEnabled() {
        ReflectionTestUtils.setField(service, "publicBaseUrl", "");
        when(senderProvider.getIfAvailable()).thenReturn(emailSender);
        when(emailSender.isConfigured()).thenReturn(true);

        assertEquals(ConsentLinkDeliveryService.DeliveryMode.DISABLED, service.mode());
    }
}
