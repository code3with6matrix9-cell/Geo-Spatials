package com.remosens.geospatials.enums.v2;

/**
 * Precision of a backend-derived public map location. The stored coordinates
 * always come from a validated canonical representative point, never from a
 * user's captured private coordinates.
 */
public enum PublicMapLocationLevel {
    STATE,
    COUNTRY
}
