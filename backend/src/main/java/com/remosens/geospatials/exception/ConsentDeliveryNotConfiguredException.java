package com.remosens.geospatials.exception;

/**
 * Raised when consent-link email delivery is disabled or no real provider is configured.
 * The admin response must not fall back to exposing a raw token by default.
 */
public class ConsentDeliveryNotConfiguredException extends RuntimeException {

    public ConsentDeliveryNotConfiguredException() {
        super("Consent-link email delivery is not configured. Configure an approved email "
                + "provider or explicitly enable the non-production manual delivery mode.");
    }
}
