package com.remosens.geospatials.exception.v2;

import java.util.Map;

public class ProfileValidationException extends RuntimeException {

    private final Map<String, String> errors;

    public ProfileValidationException(Map<String, String> errors) {
        super("Validation failed");
        this.errors = Map.copyOf(errors);
    }

    public Map<String, String> getErrors() {
        return errors;
    }
}
