package com.remosens.geospatials.exception.v2;

public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException() {
        super("Authentication is required.");
    }
}
