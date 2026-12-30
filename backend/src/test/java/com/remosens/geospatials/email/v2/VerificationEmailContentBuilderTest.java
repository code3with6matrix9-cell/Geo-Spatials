package com.remosens.geospatials.email.v2;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VerificationEmailContentBuilderTest {

    private final VerificationEmailContentBuilder builder =
            new VerificationEmailContentBuilder();

    @Test
    void buildsProfessionalGeoSpAthialsVerificationContent() {
        EmailContent content = builder.buildVerificationEmail("123456");

        assertTrue(content.subject().contains("GeoSPATIALS"));
        assertTrue(content.subject().contains("Verify"));
        assertTrue(content.body().contains("GeoSPATIALS"));
        assertTrue(content.body().contains("123456"));
        assertTrue(content.body().contains("10 minutes"));
        assertTrue(content.body().contains("Never share this code"));
        assertTrue(content.body().contains("did not initiate"));
        assertTrue(content.body().contains("ignore this email"));
        assertFalse(content.body().contains("password"));
    }

    @Test
    void toStringRedactsOtpBearingBody() {
        EmailContent content = builder.buildVerificationEmail("123456");

        assertFalse(content.toString().contains("123456"));
        assertFalse(content.toString().contains(content.body()));
        assertTrue(content.toString().contains("body=<redacted>"));
    }

    @Test
    void rejectsNonSixDigitContent() {
        assertThrows(
                IllegalArgumentException.class,
                () -> builder.buildVerificationEmail("12345")
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> builder.buildVerificationEmail("abcdef")
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> builder.buildVerificationEmail(null)
        );
    }
}
