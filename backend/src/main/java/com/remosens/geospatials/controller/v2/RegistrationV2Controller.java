package com.remosens.geospatials.controller.v2;

import com.remosens.geospatials.dto.v2.request.RegistrationRequest;
import com.remosens.geospatials.response.ApiResponse;
import com.remosens.geospatials.response.ApiResponseBuilder;
import com.remosens.geospatials.service.v2.RegistrationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/registrations")
@RequiredArgsConstructor
public class RegistrationV2Controller {

    /**
     * Generic conditional wording and an identical 202 response for new,
     * existing, and concurrently registered addresses. It does not claim that
     * an email has already been delivered; the durable outbox worker handles
     * delivery after commit.
     */
    public static final String ACCEPTED_MESSAGE =
            "If this email can be registered, a verification code will be sent.";

    private final RegistrationService registrationService;

    @RequestMapping(method = RequestMethod.POST)
    public ResponseEntity<ApiResponse<Void>> registerUser(
            @Valid @RequestBody RegistrationRequest request
    ) {
        registrationService.registerUser(request);

        return ResponseEntity
                .status(HttpStatus.ACCEPTED)
                .body(ApiResponseBuilder.success(ACCEPTED_MESSAGE, null));
    }

    /**
     * Matches other HTTP methods on this endpoint inside the V2 controller so
     * the V2-scoped exception advice can return a consistent 405 ApiResponse
     * even though Spring otherwise resolves method mismatches before selecting
     * a handler method.
     */
    @RequestMapping(
            method = {
                    RequestMethod.GET,
                    RequestMethod.PUT,
                    RequestMethod.PATCH,
                    RequestMethod.DELETE,
                    RequestMethod.HEAD
            }
    )
    public ResponseEntity<ApiResponse<Void>>
    rejectUnsupportedMethod(HttpServletRequest request)
            throws HttpRequestMethodNotSupportedException {
        throw new HttpRequestMethodNotSupportedException(
                request.getMethod(),
                java.util.List.of("POST")
        );
    }
}
