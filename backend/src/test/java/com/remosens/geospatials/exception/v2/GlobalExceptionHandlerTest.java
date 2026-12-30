package com.remosens.geospatials.exception.v2;

import com.remosens.geospatials.response.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler =
            new GlobalExceptionHandler();

    @Test
    void adviceHasUniqueBeanNameHighestPrecedenceAndV2Scope() {
        RestControllerAdvice advice = GlobalExceptionHandler.class
                .getAnnotation(RestControllerAdvice.class);

        assertEquals("v2GlobalExceptionHandler", advice.name());
        assertEquals(1, advice.basePackages().length);
        assertEquals(
                "com.remosens.geospatials.controller.v2",
                advice.basePackages()[0]
        );

        Order order = GlobalExceptionHandler.class.getAnnotation(Order.class);
        assertEquals(Ordered.HIGHEST_PRECEDENCE, order.value());
    }

    @Test
    void emailDeliveryFailureReturns503WithSafeApiResponse() {
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleEmailDelivery(new EmailDeliveryException());

        assertEquals(503, response.getStatusCode().value());
        ApiResponse<Void> body = response.getBody();
        assertTrue(body != null && !body.success());
        assertEquals(
                "Email delivery is temporarily unavailable. Please try again later.",
                body.message()
        );
        assertNull(body.data());
        assertTrue(body.timestamp() != null);
    }

    @Test
    void illegalArgumentReturns400WithoutEchoingInput() {
        String sensitive = "person@example.com 123456 password-hash";
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleIllegalArgument(
                        new IllegalArgumentException(sensitive)
                );

        assertEquals(400, response.getStatusCode().value());
        ApiResponse<Void> body = response.getBody();
        assertTrue(body != null && !body.success());
        assertEquals(
                "The request contains invalid data. Please check your input.",
                body.message()
        );
        assertFalse(body.toString().contains(sensitive));
        assertNull(body.data());
    }

    @Test
    void unexpectedFailureReturnsSanitized500() {
        String sensitive = "person@example.com 123456 SMTP body";
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleGeneralException(
                        new IllegalStateException(sensitive)
                );

        assertEquals(500, response.getStatusCode().value());
        ApiResponse<Void> body = response.getBody();
        assertTrue(body != null && !body.success());
        assertEquals("An unexpected error occurred", body.message());
        assertFalse(body.toString().contains(sensitive));
        assertNull(body.data());
    }

    @Test
    void resourceNotFoundDuplicateAndDataIntegrityUseFixedMessages() {
        String sensitive = "person@example.com 123456";
        ResponseEntity<ApiResponse<Void>> notFound =
                handler.handleNotFound(new ResourceNotFoundException(sensitive));
        ResponseEntity<ApiResponse<Void>> duplicate =
                handler.handleDuplicate(new DuplicateResourceException(sensitive));
        ResponseEntity<ApiResponse<Void>> integrity =
                handler.handleDataIntegrity(
                        new DataIntegrityViolationException(sensitive)
                );

        assertEquals(404, notFound.getStatusCode().value());
        assertEquals("The requested resource was not found.",
                notFound.getBody().message());
        assertFalse(notFound.getBody().toString().contains(sensitive));

        assertEquals(409, duplicate.getStatusCode().value());
        assertEquals("The request conflicts with existing data.",
                duplicate.getBody().message());
        assertFalse(duplicate.getBody().toString().contains(sensitive));

        assertEquals(409, integrity.getStatusCode().value());
        assertEquals("The request conflicts with existing data.",
                integrity.getBody().message());
        assertFalse(integrity.getBody().toString().contains(sensitive));
    }

    @Test
    void rateLimitReturns429WithSafeApiResponse() {
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleRateLimit(
                        new RateLimitExceededException(
                                "internal rate-limit detail"
                        )
                );

        assertEquals(429, response.getStatusCode().value());
        assertEquals(
                "Too many verification requests. Please try again later.",
                response.getBody().message()
        );
        assertFalse(response.getBody().toString()
                .contains("internal rate-limit detail"));
    }
}
