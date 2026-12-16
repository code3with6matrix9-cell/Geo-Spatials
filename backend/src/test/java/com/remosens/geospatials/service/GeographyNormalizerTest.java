package com.remosens.geospatials.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GeographyNormalizerTest {

    @Test
    void normalizesCaseWhitespaceAndPunctuation() {
        assertEquals("uttar pradesh", GeographyNormalizer.normalize("  Uttar—Pradesh  "));
        assertEquals("new delhi", GeographyNormalizer.normalize("New   Delhi"));
        assertEquals("tamil nadu", GeographyNormalizer.normalize("Tamil Nadu"));
    }

    @Test
    void stripsDiacritics() {
        assertEquals("sao paulo", GeographyNormalizer.normalize("São Paulo"));
    }

    @Test
    void blankInputBecomesNull() {
        assertNull(GeographyNormalizer.normalize(null));
        assertNull(GeographyNormalizer.normalize("   "));
        assertNull(GeographyNormalizer.normalize("---"));
    }
}
