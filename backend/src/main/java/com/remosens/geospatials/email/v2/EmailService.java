package com.remosens.geospatials.email.v2;

public interface EmailService {

    /**
     * Reports whether this delivery implementation is currently configured to
     * send email. Implementations backed by optional delivery default to
     * enabled so test doubles and future providers do not silently disable
     * delivery.
     */
    default boolean isDeliveryEnabled() {
        return true;
    }

    void sendEmail(
            String recipient,
            String subject,
            String body
    );
}
