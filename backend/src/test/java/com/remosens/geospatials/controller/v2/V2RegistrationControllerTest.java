package com.remosens.geospatials.controller.v2;

import com.remosens.geospatials.dto.v2.request.RegistrationRequest;
import com.remosens.geospatials.exception.v2.EmailDeliveryException;
import com.remosens.geospatials.service.v2.RegistrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class V2RegistrationControllerTest {

    private RegistrationService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(RegistrationService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new RegistrationV2Controller(service))
                .setControllerAdvice(
                        new com.remosens.geospatials.exception.GlobalExceptionHandler(),
                        new com.remosens.geospatials.exception.v2.GlobalExceptionHandler()
                )
                .build();
    }

    @Test
    void registrationEndpointReturnsGeneric202WithoutAccountDataOrSecrets()
            throws Exception {
        mockMvc.perform(post("/api/v2/registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Test Person",
                                  "email": "person@example.com",
                                  "password": "test-password-123",
                                  "mobileNumber": "+919876543210",
                                  "accountType": "LEARNER"
                                }
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value(
                        RegistrationV2Controller.ACCEPTED_MESSAGE
                ))
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.data.userId").doesNotExist())
                .andExpect(jsonPath("$.data.email").doesNotExist())
                .andExpect(jsonPath("$.data.emailVerified").doesNotExist())
                .andExpect(jsonPath("$.data.otp").doesNotExist())
                .andExpect(jsonPath("$.data.tokenHash").doesNotExist())
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.timestamp").exists());

        verify(service).registerUser(any(RegistrationRequest.class));
    }

    @Test
    void registrationAdvertisesConditionalFutureDeliveryNotGuaranteedDelivery()
            throws Exception {
        mockMvc.perform(post("/api/v2/registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Test Person",
                                  "email": "person@example.com",
                                  "password": "test-password-123",
                                  "mobileNumber": "+919876543210",
                                  "accountType": "LEARNER"
                                }
                                """))
                .andExpect(status().isAccepted())
                .andExpect(content().string(containsString("If this email")))
                .andExpect(content().string(containsString("will be sent")))
                .andExpect(content().string(not(containsString("has been sent"))))
                .andExpect(content().string(not(containsString("completed"))));
    }

    @Test
    void registrationEndpointMapsDisabledDeliveryToUniform503ApiResponse()
            throws Exception {
        doThrow(new EmailDeliveryException()).when(service)
                .registerUser(any(RegistrationRequest.class));

        mockMvc.perform(post("/api/v2/registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Test Person",
                                  "email": "person@example.com",
                                  "password": "test-password-123",
                                  "mobileNumber": "+919876543210",
                                  "accountType": "LEARNER"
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
    void registrationEndpointValidationFailureReturns400ApiResponse()
            throws Exception {
        mockMvc.perform(post("/api/v2/registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "",
                                  "email": "not-an-email",
                                  "password": "short",
                                  "mobileNumber": "bad",
                                  "accountType": "LEARNER"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed"));
    }
}
