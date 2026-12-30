package com.remosens.geospatials.exception.v2;

public class EmailDeliveryException extends RuntimeException {

    public EmailDeliveryException() {
        super("Unable to deliver email at this time");
    }
}
