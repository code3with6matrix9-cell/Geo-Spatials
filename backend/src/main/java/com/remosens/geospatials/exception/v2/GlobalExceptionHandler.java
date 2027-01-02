package com.remosens.geospatials.exception.v2;

import com.remosens.geospatials.response.ApiResponse;
import com.remosens.geospatials.response.ApiResponseBuilder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(
        name = "v2GlobalExceptionHandler",
        basePackages = "com.remosens.geospatials.controller.v2"
)
public class GlobalExceptionHandler {

    private static final String EMAIL_DELIVERY_MESSAGE =
            "Email delivery is temporarily unavailable. Please try again later.";
    private static final String INVALID_REQUEST_MESSAGE =
            "The request contains invalid data. Please check your input.";
    private static final String NOT_FOUND_MESSAGE =
            "The requested resource was not found.";
    private static final String CONFLICT_MESSAGE =
            "The request conflicts with existing data.";
    private static final String RATE_LIMIT_MESSAGE =
            "Too many verification requests. Please try again later.";
    private static final String METHOD_NOT_ALLOWED_MESSAGE =
            "This action is not supported on this address.";
    private static final String NOT_ACCEPTABLE_MESSAGE =
            "The requested response format is not supported.";
    private static final String UNSUPPORTED_MEDIA_TYPE_MESSAGE =
            "Send the request as JSON.";
    private static final String UNEXPECTED_MESSAGE =
            "An unexpected error occurred";
    private static final String UNAUTHORIZED_MESSAGE =
            "Authentication is required.";
    private static final String FORBIDDEN_MESSAGE =
            "You are not authorized to access this resource.";

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnauthorized(
            UnauthorizedException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponseBuilder.failure(UNAUTHORIZED_MESSAGE));
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiResponse<Void>> handleForbidden(
            ForbiddenException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(ApiResponseBuilder.failure(FORBIDDEN_MESSAGE));
    }

    @ExceptionHandler(ProfileValidationException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handleProfileValidation(
            ProfileValidationException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiResponseBuilder.failure(
                        "Validation failed",
                        exception.getErrors()
                ));
    }

    @ExceptionHandler(EmailDeliveryException.class)
    public ResponseEntity<ApiResponse<Void>> handleEmailDelivery(
            EmailDeliveryException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponseBuilder.failure(EMAIL_DELIVERY_MESSAGE));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(
            IllegalArgumentException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiResponseBuilder.failure(INVALID_REQUEST_MESSAGE));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(
            MethodArgumentTypeMismatchException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiResponseBuilder.failure(INVALID_REQUEST_MESSAGE));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(
            ResourceNotFoundException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ApiResponseBuilder.failure(NOT_FOUND_MESSAGE));
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicate(
            DuplicateResourceException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ApiResponseBuilder.failure(CONFLICT_MESSAGE));
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleRateLimit(
            RateLimitExceededException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.TOO_MANY_REQUESTS)
                .body(ApiResponseBuilder.failure(RATE_LIMIT_MESSAGE));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handleValidation(
            MethodArgumentNotValidException exception
    ) {
        Map<String, String> errors = new TreeMap<>();

        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(
                    error.getField(),
                    error.getDefaultMessage()
            );
        }

        ApiResponse<Map<String, String>> response =
                ApiResponseBuilder.failure(
                        "Validation failed",
                        errors
                );

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(response);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotAllowed(
            HttpRequestMethodNotSupportedException exception
    ) {
        Set<HttpMethod> supportedMethods =
                exception.getSupportedHttpMethods();
        ResponseEntity.BodyBuilder builder = ResponseEntity
                .status(HttpStatus.METHOD_NOT_ALLOWED)
                .contentType(MediaType.APPLICATION_JSON);
        if (supportedMethods != null && !supportedMethods.isEmpty()) {
            builder.header(
                    HttpHeaders.ALLOW,
                    supportedMethods.stream()
                            .map(HttpMethod::name)
                            .sorted()
                            .collect(Collectors.joining(", "))
            );
        }
        return builder.body(ApiResponseBuilder.failure(
                METHOD_NOT_ALLOWED_MESSAGE
        ));
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<ApiResponse<Void>> handleMediaTypeNotAcceptable(
            HttpMediaTypeNotAcceptableException exception
    ) {
        return frameworkError(
                HttpStatus.NOT_ACCEPTABLE,
                NOT_ACCEPTABLE_MESSAGE
        );
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException exception
    ) {
        return frameworkError(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                UNSUPPORTED_MEDIA_TYPE_MESSAGE
        );
    }

    private static ResponseEntity<ApiResponse<Void>> frameworkError(
            HttpStatus status,
            String message
    ) {
        return ResponseEntity
                .status(status)
                // Preserve the V2 JSON body even when the client asked for an
                // unsupported response format (HTTP 406).
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponseBuilder.failure(message));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidRequest(
            HttpMessageNotReadableException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiResponseBuilder.failure(
                        "Invalid request body or unsupported field value"
                ));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrity(
            DataIntegrityViolationException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ApiResponseBuilder.failure(CONFLICT_MESSAGE));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGeneralException(
            Exception exception
    ) {
        // Never log the exception object: it can contain SMTP details,
        // verification codes, recipients, or request data.
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponseBuilder.failure(UNEXPECTED_MESSAGE));
    }
}
