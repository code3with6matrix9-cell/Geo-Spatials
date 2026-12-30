package com.remosens.geospatials.service;

/**
 * Provider-neutral email boundary. Implementations may use SMTP, an HTTP email API, or
 * another approved provider. No implementation is considered configured merely because
 * the application has an email dependency; {@link #isConfigured()} must reflect real
 * credentials and a sender address.
 */
public interface EmailSender {

    boolean isConfigured();

    void send(EmailMessage message);
}
