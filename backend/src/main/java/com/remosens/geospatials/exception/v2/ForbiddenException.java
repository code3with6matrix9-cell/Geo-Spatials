package com.remosens.geospatials.exception.v2;

public class ForbiddenException extends RuntimeException {

    public ForbiddenException() {
        super("You are not authorized to access this resource.");
    }
}
