package com.remosens.geospatials.exception;

/** Raised when an approved consent-link email could not be handed to the provider. */
public class ConsentDeliveryException extends RuntimeException {

    public ConsentDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
