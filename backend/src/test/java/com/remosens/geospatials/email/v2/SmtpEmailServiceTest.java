package com.remosens.geospatials.email.v2;

import com.remosens.geospatials.config.v2.EmailConfig;
import com.remosens.geospatials.exception.v2.EmailDeliveryException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SmtpEmailServiceTest {

    @Test
    void disabledServiceRejectsDeliveryWithoutSendingAndRequiresNoCredentials() {
        EmailConfig config = new EmailConfig();
        SmtpEmailService service = new SmtpEmailService(config);

        assertFalse(service.isDeliveryEnabled());
        ReflectionTestUtils.invokeMethod(service, "initialize");

        assertNull(ReflectionTestUtils.getField(service, "mailSender"));

        EmailDeliveryException exception = assertThrows(
                EmailDeliveryException.class,
                () -> service.sendEmail(
                        "recipient@example.com",
                        "Subject",
                        "Body"
                )
        );
        assertEquals("Unable to deliver email at this time", exception.getMessage());
        assertNull(exception.getCause());
    }

    @Test
    void enabledServiceConfiguresGmailAuthStartTlsAndSeparateTimeouts() {
        EmailConfig config = enabledConfig();
        config.setConnectionTimeout(1111);
        config.setReadTimeout(2222);
        config.setWriteTimeout(3333);

        SmtpEmailService service = new SmtpEmailService(config);
        assertTrue(service.isDeliveryEnabled());
        ReflectionTestUtils.invokeMethod(service, "initialize");

        JavaMailSenderImpl sender = (JavaMailSenderImpl) ReflectionTestUtils
                .getField(service, "mailSender");
        assertNotNull(sender);
        assertEquals("smtp.gmail.com", sender.getHost());
        assertEquals(587, sender.getPort());
        assertEquals("sender@example.com", sender.getUsername());
        assertEquals("UTF-8", sender.getDefaultEncoding());

        Properties properties = sender.getJavaMailProperties();
        assertEquals("true", properties.getProperty("mail.smtp.auth"));
        assertEquals("true", properties.getProperty("mail.smtp.starttls.enable"));
        assertEquals("true", properties.getProperty("mail.smtp.starttls.required"));
        assertEquals(
                "true",
                properties.getProperty("mail.smtp.ssl.checkserveridentity")
        );
        assertEquals("1111", properties.getProperty("mail.smtp.connectiontimeout"));
        assertEquals("2222", properties.getProperty("mail.smtp.timeout"));
        assertEquals("3333", properties.getProperty("mail.smtp.writetimeout"));
    }

    @Test
    void sendsUtf8MessageWithValidatedSenderAndRecipientHeaders() throws Exception {
        EmailConfig config = enabledConfig();
        SmtpEmailService service = new SmtpEmailService(config);
        JavaMailSenderImpl sender = mock(JavaMailSenderImpl.class);
        MimeMessage mimeMessage = new MimeMessage(
                Session.getInstance(new Properties())
        );
        when(sender.createMimeMessage()).thenReturn(mimeMessage);
        ReflectionTestUtils.setField(service, "mailSender", sender);

        service.sendEmail(
                "recipient@example.com",
                "Verify your GeoSPATIALS email address",
                "Use code 123456"
        );

        ArgumentCaptor<MimeMessage> captor =
                ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(captor.capture());

        MimeMessage sent = captor.getValue();
        sent.saveChanges();
        assertEquals(
                "Verify your GeoSPATIALS email address",
                sent.getSubject()
        );
        assertEquals(1, sent.getAllRecipients().length);
        assertEquals(
                "recipient@example.com",
                sent.getAllRecipients()[0].toString()
        );
        assertTrue(sent.getFrom()[0].toString().contains("sender@example.com"));
        assertTrue(sent.getFrom()[0].toString().contains("GeoSPATIALS"));
        assertTrue(String.valueOf(sent.getContent()).contains("Use code 123456"));
        assertTrue(sent.getContentType().toLowerCase().contains("text/plain"));
        assertTrue(sent.getHeader("Content-Type")[0]
                .toLowerCase()
                .contains("utf-8"));
    }

    @Test
    void rejectsMissingAndInvalidRecipientAndHeadersBeforeSending() {
        EmailConfig config = enabledConfig();
        SmtpEmailService service = new SmtpEmailService(config);
        JavaMailSenderImpl sender = mock(JavaMailSenderImpl.class);
        ReflectionTestUtils.setField(service, "mailSender", sender);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendEmail(null, "Subject", "Body")
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendEmail(" ", "Subject", "Body")
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendEmail("not-an-email", "Subject", "Body")
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendEmail("recipient@example.com", " ", "Body")
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendEmail(
                        "recipient@example.com",
                        "Subject",
                        " "
                )
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendEmail(
                        "victim@example.com\r\nBcc: attacker@example.com",
                        "Subject",
                        "Body"
                )
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendEmail(
                        "recipient@example.com",
                        "Subject\r\nBcc: attacker@example.com",
                        "Body"
                )
        );

        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void smtpFailureIsSanitizedAndDoesNotRetainProviderDetails() {
        EmailConfig config = enabledConfig();
        SmtpEmailService service = new SmtpEmailService(config);
        JavaMailSenderImpl sender = mock(JavaMailSenderImpl.class);
        MimeMessage mimeMessage = new MimeMessage(
                Session.getInstance(new Properties())
        );
        when(sender.createMimeMessage()).thenReturn(mimeMessage);
        doThrow(new MailSendException(
                "SMTP rejected recipient@example.com with code 654321 and body secret"
        )).when(sender).send(any(MimeMessage.class));
        ReflectionTestUtils.setField(service, "mailSender", sender);

        EmailDeliveryException exception = assertThrows(
                EmailDeliveryException.class,
                () -> service.sendEmail(
                        "recipient@example.com",
                        "Verify",
                        "Use code 654321"
                )
        );

        assertEquals("Unable to deliver email at this time", exception.getMessage());
        assertNull(exception.getCause());
        assertFalse(exception.getMessage().contains("654321"));
        assertFalse(exception.getMessage().contains("recipient@example.com"));
        assertFalse(exception.getMessage().contains("secret"));
    }

    @Test
    void messageConstructionFailureIsAlsoSanitized() {
        EmailConfig config = enabledConfig();
        SmtpEmailService service = new SmtpEmailService(config);
        JavaMailSenderImpl sender = mock(JavaMailSenderImpl.class);
        when(sender.createMimeMessage()).thenThrow(
                new IllegalStateException(
                        "recipient@example.com code 654321 body content"
                )
        );
        ReflectionTestUtils.setField(service, "mailSender", sender);

        EmailDeliveryException exception = assertThrows(
                EmailDeliveryException.class,
                () -> service.sendEmail(
                        "recipient@example.com",
                        "Verify",
                        "Use code 654321"
                )
        );

        assertEquals("Unable to deliver email at this time", exception.getMessage());
        assertNull(exception.getCause());
        assertFalse(exception.getMessage().contains("654321"));
        assertFalse(exception.getMessage().contains("recipient@example.com"));
    }

    private static EmailConfig enabledConfig() {
        EmailConfig config = new EmailConfig();
        config.setEnabled(true);
        config.setHost("smtp.gmail.com");
        config.setPort(587);
        config.setUsername("sender@example.com");
        config.setPassword("test-only-app-password");
        config.setFromAddress("sender@example.com");
        config.setFromName("GeoSPATIALS");
        return config;
    }
}
