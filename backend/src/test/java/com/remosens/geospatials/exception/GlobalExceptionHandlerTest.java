package com.remosens.geospatials.exception;

import com.remosens.geospatials.dto.ApiError;
import com.remosens.geospatials.enums.RegistrantRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(OutputCaptureExtension.class)
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void dataIntegrityDetailsAreNotReturnedOrLogged(CapturedOutput output) {
        String sensitive = "person@example.invalid 555-0101 SELECT * FROM learners";
        ResponseEntity<ApiError> response = handler.handleDataIntegrity(
                new DataIntegrityViolationException(sensitive), request());

        assertTrue(response.getBody().message().contains("conflicts with existing data"));
        assertNoSensitiveText(response.getBody().toString(), output.getOut(), sensitive);
    }

    @Test
    void unexpectedExceptionDetailsAreNotReturnedOrLogged(CapturedOutput output) {
        String sensitive = "person@example.invalid raw-consent-token 12.345678,98.765432";
        ResponseEntity<ApiError> response = handler.handleUnexpected(
                new IllegalStateException(sensitive), request());

        assertTrue(response.getBody().message().contains("went wrong"));
        assertNoSensitiveText(response.getBody().toString(), output.getOut(), sensitive);
    }

    @Test
    void invalidInputMessageIsGeneric(CapturedOutput output) {
        String sensitive = "owner 00000000-0000-0000-0000-000000000001";
        ResponseEntity<ApiError> response = handler.handleIllegalArgument(
                new IllegalArgumentException(sensitive), request());

        assertTrue(response.getBody().message().contains("invalid data"));
        assertFalse(response.getBody().toString().contains(sensitive));
        assertFalse(output.getOut().contains(sensitive));
    }

    @Test
    void duplicateRegistrationDoesNotEchoTheEmailAddress() {
        String email = "private-member@example.invalid";
        ResponseEntity<ApiError> response = handler.handleDuplicate(
                new DuplicateRegistrationException(RegistrantRole.LEARNER, email), request());

        assertFalse(response.getBody().toString().contains(email));
    }

    @Test
    void consentDeliveryFailureDoesNotExposeTheRawTokenOrRecipient(CapturedOutput output) {
        String sensitive = "raw-consent-token private-member@example.invalid";
        ResponseEntity<ApiError> response = handler.handleConsentDelivery(
                new ConsentDeliveryException("send failed", new IllegalStateException(sensitive)),
                request());

        assertFalse(response.getBody().toString().contains(sensitive));
        assertFalse(output.getOut().contains(sensitive));
    }

    @Test
    void errorPathUsesTheSafeRoutePatternInsteadOfAnOwnerUuid() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setRequestURI("/api/v1/admin/map/consents/LEARNER/00000000-0000-0000-0000-000000000001/revoke");

        ResponseEntity<ApiError> response = handler.handleIllegalArgument(
                new IllegalArgumentException("Invalid owner"), new ServletWebRequest(request));

        assertFalse(response.getBody().path().contains("00000000-0000-0000-0000-000000000001"));
    }

    private static void assertNoSensitiveText(String response, String log, String sensitive) {
        assertFalse(response.contains(sensitive));
        assertFalse(log.contains(sensitive));
        assertFalse(log.contains("SELECT *"));
    }

    private static ServletWebRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setRequestURI("/api/v1/test");
        return new ServletWebRequest(request);
    }
}
