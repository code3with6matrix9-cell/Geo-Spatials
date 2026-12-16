package com.remosens.geospatials.exception;

/** Raised when a consent link token is unknown, expired, used or revoked. */
public class InvalidConsentTokenException extends RuntimeException {

    public InvalidConsentTokenException() {
        super("This consent link is invalid, expired, or has already been used.");
    }
}
