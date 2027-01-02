package com.remosens.geospatials.controller.v2;

import com.remosens.geospatials.dto.v2.request.EmailVerificationRequest;
import com.remosens.geospatials.dto.v2.request.ResendVerificationRequest;
import com.remosens.geospatials.dto.v2.response.VerificationResponse;
import com.remosens.geospatials.exception.v2.EmailDeliveryException;
import com.remosens.geospatials.service.v2.EmailVerificationService;
import com.remosens.geospatials.service.v2.V2SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class V2EmailVerificationControllerTest {

    private EmailVerificationService service;
    private V2SessionService sessionService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(EmailVerificationService.class);
        sessionService = mock(V2SessionService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new EmailVerificationController(service, sessionService))
                .setControllerAdvice(
                        new com.remosens.geospatials.exception.GlobalExceptionHandler(),
                        new com.remosens.geospatials.exception.v2.GlobalExceptionHandler()
                )
                .build();
    }

    @Test
    void verifyEndpointReturnsApiResponseOnSuccess() throws Exception {
        when(service.verifyEmail(any(EmailVerificationRequest.class)))
                .thenReturn(new VerificationResponse(
                        "person@example.com",
                        true
                ));

        mockMvc.perform(post("/api/v2/email-verification/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "person@example.com",
                                  "otp": "123456"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value(
                        "Email verified successfully"
                ))
                .andExpect(jsonPath("$.data.email").value(
                        "person@example.com"
                ))
                .andExpect(jsonPath("$.data.emailVerified").value(true))
                .andExpect(jsonPath("$.data.otp").doesNotExist())
                .andExpect(jsonPath("$.data.tokenHash").doesNotExist())
                .andExpect(jsonPath("$.timestamp").exists());

        verify(sessionService).establishSessionForVerifiedEmail(
                eq("person@example.com"),
                any(),
                any()
        );
    }

    @Test
    void verifyEndpointAcceptsCodeAliasAndValidatesRequestBody() throws Exception {
        when(service.verifyEmail(any(EmailVerificationRequest.class)))
                .thenReturn(new VerificationResponse(
                        "person@example.com",
                        true
                ));

        mockMvc.perform(post("/api/v2/email-verification/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "person@example.com",
                                  "code": "123456"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/v2/email-verification/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "not-an-email",
                                  "otp": "123"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.data.email").exists())
                .andExpect(jsonPath("$.data.otp").exists())
                .andExpect(jsonPath("$.status").doesNotExist());
    }

    @Test
    void verifyEndpointMapsEmailDeliveryFailureTo503ApiResponse() throws Exception {
        when(service.verifyEmail(any(EmailVerificationRequest.class)))
                .thenThrow(new EmailDeliveryException());

        mockMvc.perform(post("/api/v2/email-verification/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "person@example.com",
                                  "otp": "123456"
                                }
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "Email delivery is temporarily unavailable. Please try again later."
                ))
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.status").doesNotExist());
    }

    @Test
    void verifyEndpointMapsIllegalArgumentToSafe400Response() throws Exception {
        String sensitive = "person@example.com 123456";
        when(service.verifyEmail(any(EmailVerificationRequest.class)))
                .thenThrow(new IllegalArgumentException(sensitive));

        mockMvc.perform(post("/api/v2/email-verification/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "person@example.com",
                                  "otp": "123456"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "The request contains invalid data. Please check your input."
                ))
                .andExpect(content().string(not(containsString(sensitive))));

        verifyNoInteractions(sessionService);
    }

    @Test
    void verifyEndpointMapsUnexpectedFailureToSanitized500ApiResponse()
            throws Exception {
        String sensitive = "person@example.com 123456 smtp-body";
        when(service.verifyEmail(any(EmailVerificationRequest.class)))
                .thenThrow(new IllegalStateException(sensitive));

        mockMvc.perform(post("/api/v2/email-verification/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "person@example.com",
                                  "otp": "123456"
                                }
                                """))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "An unexpected error occurred"
                ))
                .andExpect(content().string(not(containsString(sensitive))))
                .andExpect(jsonPath("$.status").doesNotExist());
    }

    @Test
    void resendEndpointReturnsGenericAcceptedResponseAndValidatesEmail()
            throws Exception {
        when(service.resendVerification(any(ResendVerificationRequest.class)))
                .thenReturn(new VerificationResponse(
                        "person@example.com",
                        false
                ));

        mockMvc.perform(post("/api/v2/email-verification/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "person@example.com"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value(
                        "If an account with this email requires verification, a new verification code will be sent."
                ))
                .andExpect(content().string(not(containsString("has been sent"))))
                .andExpect(jsonPath("$.data.email").value(
                        "person@example.com"
                ))
                .andExpect(jsonPath("$.data.emailVerified").value(false));

        mockMvc.perform(post("/api/v2/email-verification/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "not-an-email"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void resendEndpointMapsDisabledDeliveryToUniform503ApiResponse()
            throws Exception {
        when(service.resendVerification(any(ResendVerificationRequest.class)))
                .thenThrow(new EmailDeliveryException());

        mockMvc.perform(post("/api/v2/email-verification/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "person@example.com"
                                }
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "Email delivery is temporarily unavailable. Please try again later."
                ))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void invalidRequestBodyReturnsValidationErrorWithoutCallingService()
            throws Exception {
        mockMvc.perform(post("/api/v2/email-verification/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "",
                                  "otp": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(service);
    }
}
