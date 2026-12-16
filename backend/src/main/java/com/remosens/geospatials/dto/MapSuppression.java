package com.remosens.geospatials.dto;

/** Diagnostics for suppressed buckets. Never exposes exact hidden counts. */
public record MapSuppression(int belowThreshold, boolean fallbackApplied) {
}
