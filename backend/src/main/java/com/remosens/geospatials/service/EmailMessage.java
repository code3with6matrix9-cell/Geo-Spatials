package com.remosens.geospatials.service;

/** Provider-neutral outbound email payload. */
public record EmailMessage(
        String to,
        String subject,
        String body
) {
}
