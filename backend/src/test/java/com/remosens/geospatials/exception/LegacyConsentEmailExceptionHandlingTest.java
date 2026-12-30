package com.remosens.geospatials.exception;

import com.remosens.geospatials.dto.ApiError;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyConsentEmailExceptionHandlingTest {

    private final GlobalExceptionHandler handler =
            new GlobalExceptionHandler();

    @Test
    void consentDeliveryFailureStillReturns503WithLegacyApiErrorFormat() {
        String sensitive = "raw-consent-token person@example.com";
        ResponseEntity<ApiError> response = handler.handleConsentDelivery(
                new ConsentDeliveryException(
                        "send failed",
                        new IllegalStateException(sensitive)
                ),
                request("/api/v1/admin/map/consent-links")
        );

        assertEquals(503, response.getStatusCode().value());
        ApiError body = response.getBody();
        assertEquals(503, body.status());
        assertEquals("Service Unavailable", body.error());
        assertEquals(
                "The consent email could not be delivered. No link was returned to the administrator.",
                body.message()
        );
        assertEquals("/api/v1/admin/map/consent-links", body.path());
        assertTrue(body.fieldErrors().isEmpty());
        assertFalse(body.toString().contains(sensitive));
    }

    @Test
    void consentDeliveryNotConfiguredStillReturns503WithLegacyApiErrorFormat() {
        ResponseEntity<ApiError> response =
                handler.handleConsentDeliveryNotConfigured(
                        new ConsentDeliveryNotConfiguredException(),
                        request("/api/v1/admin/map/consent-links")
                );

        assertEquals(503, response.getStatusCode().value());
        ApiError body = response.getBody();
        assertEquals(503, body.status());
        assertEquals(
                "Consent-link email delivery is not configured. Configure an approved email "
                        + "provider or explicitly enable the non-production manual delivery mode.",
                body.message()
        );
        assertEquals("/api/v1/admin/map/consent-links", body.path());
    }

    private static ServletWebRequest request(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setRequestURI(path);
        request.setAttribute(
                org.springframework.web.servlet.HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE,
                path
        );
        return new ServletWebRequest(request);
    }
}
