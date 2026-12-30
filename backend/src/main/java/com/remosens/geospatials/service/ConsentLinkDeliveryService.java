package com.remosens.geospatials.service;

import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.exception.ConsentDeliveryException;
import com.remosens.geospatials.exception.ConsentDeliveryNotConfiguredException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Delivers one-time consent links through a provider-neutral {@link EmailSender}.
 *
 * <p>Email delivery is the production path. If no real provider is configured, the
 * default behavior is to fail closed and never return the raw token. A deliberately
 * explicit non-production mode can return the token once to the authenticated admin for
 * manual delivery, but it is disabled by default.</p>
 */
@Service
@RequiredArgsConstructor
public class ConsentLinkDeliveryService {

    public static final String STATUS_EMAIL_SENT = "EMAIL_SENT";
    public static final String STATUS_MANUAL_DELIVERY = "MANUAL_DELIVERY";

    private static final DateTimeFormatter EXPIRY_FORMAT =
            DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC);

    private final ObjectProvider<EmailSender> emailSenderProvider;
    private final ConsentRecipientResolver recipientResolver;

    @Value("${app.map.consent-links.email-enabled:false}")
    private boolean emailEnabled;

    @Value("${app.map.consent-links.allow-manual-delivery:false}")
    private boolean allowManualDelivery;

    @Value("${app.map.consent-links.public-base-url:}")
    private String publicBaseUrl;

    @Value("${app.map.consent-links.from-address:}")
    private String fromAddress;

    @Value("${app.map.consent-links.subject:Your GEOSPATIALS community-map consent link}")
    private String subject;

    public DeliveryMode mode() {
        if (emailEnabled && configuredEmailSender() != null && validBaseUrl() != null) {
            return DeliveryMode.EMAIL;
        }
        if (allowManualDelivery) {
            return DeliveryMode.MANUAL;
        }
        return DeliveryMode.DISABLED;
    }

    public DeliveryResult deliver(
            RegistrantRole ownerType,
            UUID ownerId,
            String rawToken,
            Instant expiresAt) {

        DeliveryMode mode = mode();
        if (mode == DeliveryMode.DISABLED) {
            throw new ConsentDeliveryNotConfiguredException();
        }
        if (mode == DeliveryMode.MANUAL) {
            return new DeliveryResult(STATUS_MANUAL_DELIVERY, rawToken);
        }

        EmailSender sender = configuredEmailSender();
        String baseUrl = validBaseUrl();
        if (sender == null || baseUrl == null) {
            throw new ConsentDeliveryNotConfiguredException();
        }

        String recipient = recipientResolver.emailFor(ownerType, ownerId);
        String link = baseUrl + "/consent?token="
                + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
        String body = """
                You are invited to review and confirm your GEOSPATIALS community-map
                aggregate consent choice.

                Open this one-time link before %s:
                %s

                If you were not expecting this message, you can ignore it. The link
                expires automatically and can be used only once.
                """.formatted(EXPIRY_FORMAT.format(expiresAt), link);

        try {
            sender.send(new EmailMessage(recipient, subject, body));
        } catch (RuntimeException ex) {
            // Never include the raw token or recipient address in the exception chain.
            throw new ConsentDeliveryException(
                    "The consent email could not be delivered. The link was not returned to the administrator.",
                    ex);
        }

        return new DeliveryResult(STATUS_EMAIL_SENT, null);
    }

    private EmailSender configuredEmailSender() {
        EmailSender sender = emailSenderProvider.getIfAvailable();
        if (sender == null || !sender.isConfigured()) {
            return null;
        }
        if (fromAddress == null || fromAddress.isBlank()) {
            return null;
        }
        return sender;
    }

    private String validBaseUrl() {
        if (publicBaseUrl == null || publicBaseUrl.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(publicBaseUrl.trim());
            if (uri.getScheme() == null
                    || (!"https".equalsIgnoreCase(uri.getScheme())
                    && !"http".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null) {
                return null;
            }
            return publicBaseUrl.trim().replaceAll("/+$", "");
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public enum DeliveryMode {
        EMAIL,
        MANUAL,
        DISABLED
    }

    public record DeliveryResult(String status, String rawTokenForManualDelivery) {
    }
}
