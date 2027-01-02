package com.remosens.geospatials.enums.v2;

/**
 * How a V2 profile location was supplied. MANUAL means the user entered the
 * descriptive location without GPS coordinates; BROWSER means an explicit
 * browser geolocation action supplied the coordinates.
 */
public enum ProfileLocationSource {
    MANUAL,
    BROWSER
}
