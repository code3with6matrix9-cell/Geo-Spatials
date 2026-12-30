package com.remosens.geospatials.exception;

import com.remosens.geospatials.dto.ApiError;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(DuplicateRegistrationException.class)
    public ResponseEntity<ApiError> handleDuplicate(
            DuplicateRegistrationException ex,
            WebRequest request) {

        return respond(
                HttpStatus.CONFLICT,
                "A registration with these details already exists.",
                request,
                Map.of("email", "A registration with these details already exists.")
        );
    }

    @ExceptionHandler(InvalidConsentTokenException.class)
    public ResponseEntity<ApiError> handleInvalidConsentToken(
            InvalidConsentTokenException ex,
            WebRequest request) {

        return respond(
                HttpStatus.GONE,
                ex.getMessage(),
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler(ConsentDeliveryNotConfiguredException.class)
    public ResponseEntity<ApiError> handleConsentDeliveryNotConfigured(
            ConsentDeliveryNotConfiguredException ex,
            WebRequest request) {

        return respond(
                HttpStatus.SERVICE_UNAVAILABLE,
                ex.getMessage(),
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler(ConsentDeliveryException.class)
    public ResponseEntity<ApiError> handleConsentDelivery(
            ConsentDeliveryException ex,
            WebRequest request) {

        log.warn("Consent-link email delivery failed without exposing token or recipient");
        return respond(
                HttpStatus.SERVICE_UNAVAILABLE,
                "The consent email could not be delivered. No link was returned to the administrator.",
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthentication(
            AuthenticationException ex,
            WebRequest request) {

        // Authentication failures are deliberately generic: do not reveal whether the
        // username exists or which credential was wrong.
        return respond(
                HttpStatus.UNAUTHORIZED,
                "Administrator authentication failed.",
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArgument(
            IllegalArgumentException ex,
            WebRequest request) {

        return respond(
                HttpStatus.BAD_REQUEST,
                "The request contains invalid data. Please check your input.",
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiError> handleIllegalState(
            IllegalStateException ex,
            WebRequest request) {

        return respond(
                HttpStatus.CONFLICT,
                "The requested operation conflicts with the current state.",
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(
            DataIntegrityViolationException ex,
            WebRequest request) {

        log.warn("Data integrity violation on {} {}", method(request), path(request));

        return respond(
                HttpStatus.CONFLICT,
                "The request conflicts with existing data.",
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(
            Exception ex,
            WebRequest request) {

        log.error("Unhandled request failure: type={} method={} path={}",
                ex.getClass().getName(), method(request), path(request));

        return respond(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Something went wrong on our side. Please try again in a few minutes.",
                request,
                Collections.emptyMap()
        );
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        Map<String, String> fieldErrors = new LinkedHashMap<>();

        ex.getBindingResult()
                .getFieldErrors()
                .forEach(error -> fieldErrors.putIfAbsent(
                        topLevelField(error.getField()),
                        "Invalid value"
                ));

        ApiError body = ApiError.of(
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                "Some fields need your attention. Correct them and try again.",
                path(request),
                fieldErrors
        );

        return new ResponseEntity<>(
                body,
                headers,
                HttpStatus.BAD_REQUEST
        );
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        ApiError body = ApiError.of(
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                "The request body is missing, contains invalid JSON, or has an invalid field value.",
                path(request),
                Collections.emptyMap()
        );

        return new ResponseEntity<>(
                body,
                headers,
                HttpStatus.BAD_REQUEST
        );
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex,
            @Nullable Object body,
            HttpHeaders headers,
            HttpStatusCode statusCode,
            WebRequest request) {

        HttpStatus status = HttpStatus.resolve(statusCode.value());

        String reason = status != null
                ? status.getReasonPhrase()
                : "Error";

        ApiError error = ApiError.of(
                statusCode.value(),
                reason,
                friendlyMessage(statusCode.value()),
                path(request),
                Collections.emptyMap()
        );

        return new ResponseEntity<>(
                error,
                headers,
                statusCode
        );
    }

    private ResponseEntity<ApiError> respond(
            HttpStatus status,
            String message,
            WebRequest request,
            Map<String, String> fieldErrors) {

        return ResponseEntity.status(status)
                .body(
                        ApiError.of(
                                status.value(),
                                status.getReasonPhrase(),
                                message,
                                path(request),
                                fieldErrors
                        )
                );
    }

    private static String path(WebRequest request) {
        if (request instanceof ServletWebRequest servletWebRequest) {
            Object pattern = servletWebRequest.getRequest()
                    .getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            return pattern instanceof String safePattern ? safePattern : "/";
        }

        return "";
    }

    private static String method(WebRequest request) {
        if (request instanceof ServletWebRequest servletWebRequest) {
            return servletWebRequest.getRequest().getMethod();
        }

        return "";
    }

    private static String topLevelField(String field) {
        int bracket = field.indexOf('[');

        return bracket > 0
                ? field.substring(0, bracket)
                : field;
    }

    private static String friendlyMessage(int status) {
        return switch (status) {
            case 400 -> "The request contains invalid data. Please check your input.";
            case 404 -> "We could not find what you asked for.";
            case 405 -> "This action is not supported on this address.";
            case 415 -> "Send the request as JSON.";
            default -> "The request could not be completed.";
        };
    }
}