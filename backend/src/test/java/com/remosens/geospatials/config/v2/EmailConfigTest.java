package com.remosens.geospatials.config.v2;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailConfigTest {

    @Test
    void disabledConfigurationNeedsNoCredentialsAndAcceptsInactiveValues() {
        EmailConfig config = new EmailConfig();
        config.setEnabled(false);
        config.setHost("not-gmail.invalid");
        config.setPort(25);
        config.setUsername(null);
        config.setPassword(null);
        config.setFromAddress(null);
        config.setFromName("");
        config.setConnectionTimeout(0);
        config.setReadTimeout(0);
        config.setWriteTimeout(0);

        assertTrue(config.isHostValid());
        assertTrue(config.isPortValid());
        assertTrue(config.isFromAddressValid());
        assertTrue(config.isCredentialsValid());
        assertTrue(config.isTimeoutsValid());
        assertTrue(config.isFromNameValid());
    }

    @Test
    void validEnabledConfigurationUsesGmailOverStartTlsCompatibleSettings() {
        EmailConfig config = validConfig();

        assertTrue(config.isHostValid());
        assertTrue(config.isPortValid());
        assertTrue(config.isFromAddressValid());
        assertTrue(config.isCredentialsValid());
        assertTrue(config.isTimeoutsValid());
        assertTrue(config.isFromNameValid());
    }

    @Test
    void enabledConfigurationRejectsNonGmailHostAndWrongPort() {
        EmailConfig config = validConfig();
        config.setHost("smtp.example.com");
        config.setPort(465);

        assertFalse(config.isHostValid());
        assertFalse(config.isPortValid());
    }

    @Test
    void enabledConfigurationRejectsMissingCredentialsAndInvalidSender() {
        EmailConfig config = validConfig();
        config.setUsername(" ");
        config.setPassword(null);
        config.setFromAddress("not-an-email");

        assertFalse(config.isCredentialsValid());
        assertFalse(config.isFromAddressValid());
    }

    @Test
    void enabledConfigurationValidatesAllThreeTimeouts() {
        EmailConfig config = validConfig();

        config.setConnectionTimeout(0);
        assertFalse(config.isTimeoutsValid());
        config.setConnectionTimeout(30001);
        assertFalse(config.isTimeoutsValid());

        config.setConnectionTimeout(5000);
        config.setReadTimeout(0);
        assertFalse(config.isTimeoutsValid());
        config.setReadTimeout(30001);
        assertFalse(config.isTimeoutsValid());

        config.setReadTimeout(5000);
        config.setWriteTimeout(0);
        assertFalse(config.isTimeoutsValid());
        config.setWriteTimeout(30001);
        assertFalse(config.isTimeoutsValid());
    }

    @Test
    void enabledConfigurationRejectsInvalidSenderDisplayName() {
        EmailConfig config = validConfig();
        config.setFromName("Geo\nSPATIALS");
        assertFalse(config.isFromNameValid());

        config.setFromName("   ");
        assertFalse(config.isFromNameValid());
    }

    static EmailConfig validConfig() {
        EmailConfig config = new EmailConfig();
        config.setEnabled(true);
        config.setHost("smtp.gmail.com");
        config.setPort(587);
        config.setUsername("sender@example.com");
        config.setPassword("test-only-app-password");
        config.setFromAddress("sender@example.com");
        config.setFromName("GeoSPATIALS");
        config.setConnectionTimeout(1111);
        config.setReadTimeout(2222);
        config.setWriteTimeout(3333);
        return config;
    }
}
