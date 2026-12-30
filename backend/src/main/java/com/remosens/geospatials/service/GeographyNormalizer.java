package com.remosens.geospatials.service;

import java.text.Normalizer;
import java.util.Locale;

/** Deterministic normalization for controlled geography matching. */
public final class GeographyNormalizer {

    private GeographyNormalizer() {
    }

    /**
     * Trim, Unicode-normalize, case-fold, strip punctuation and collapse whitespace.
     * The result is a lookup key only; canonical display labels are preserved separately.
     */
    public static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String decomposed = Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        String folded = decomposed.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim()
                .replaceAll("\\s+", " ");
        return folded.isEmpty() ? null : folded;
    }
}
