package com.remosens.geospatials.controller.v2;

import com.remosens.geospatials.dto.v2.request.EmailVerificationRequest;
import com.remosens.geospatials.dto.v2.request.ResendVerificationRequest;
import com.remosens.geospatials.dto.v2.response.VerificationResponse;
import com.remosens.geospatials.response.ApiResponse;
import com.remosens.geospatials.response.ApiResponseBuilder;
import com.remosens.geospatials.service.v2.EmailVerificationService;
import com.remosens.geospatials.service.v2.V2SessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v2/email-verification")
@RequiredArgsConstructor
public class EmailVerificationController {

    private final EmailVerificationService emailVerificationService;
    private final V2SessionService sessionService;

    @PostMapping("/verify")
    public ResponseEntity<ApiResponse<VerificationResponse>> verifyEmail(
            @Valid @RequestBody EmailVerificationRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        VerificationResponse result =
                emailVerificationService.verifyEmail(request);

        // Establish authenticated V2 session only after verification succeeds.
        sessionService.establishSessionForVerifiedEmail(
                result.email(),
                httpRequest,
                httpResponse
        );

        return ResponseEntity.ok(
                ApiResponseBuilder.success(
                        "Email verified successfully",
                        result
                )
        );
    }

    @PostMapping("/resend")
    public ResponseEntity<ApiResponse<VerificationResponse>> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request
    ) {
        VerificationResponse response =
                emailVerificationService.resendVerification(request);

        return ResponseEntity.ok(
                ApiResponseBuilder.success(
                        "If an account with this email requires verification, a new verification code will be sent.",
                        response
                )
        );
    }

    /**
     * Matches unsupported methods on the V2 email-verification endpoints
     * inside the controller so V2 framework errors keep the V2 ApiResponse
     * contract.
     */
    @RequestMapping(
            path = {"/verify", "/resend"},
            method = {
                    RequestMethod.GET,
                    RequestMethod.PUT,
                    RequestMethod.PATCH,
                    RequestMethod.DELETE,
                    RequestMethod.HEAD
            }
    )
    public ResponseEntity<ApiResponse<VerificationResponse>>
    rejectUnsupportedMethod(HttpServletRequest request)
            throws HttpRequestMethodNotSupportedException {
        throw new HttpRequestMethodNotSupportedException(
                request.getMethod(),
                List.of("POST")
        );
    }
}
