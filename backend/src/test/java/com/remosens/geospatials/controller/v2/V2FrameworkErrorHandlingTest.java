package com.remosens.geospatials.controller.v2;

import com.remosens.geospatials.service.v2.EmailVerificationService;
import com.remosens.geospatials.service.v2.RegistrationService;
import com.remosens.geospatials.service.v2.V2SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class V2FrameworkErrorHandlingTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(
                        new RegistrationV2Controller(
                                mock(RegistrationService.class)
                        ),
                        new EmailVerificationController(
                                mock(EmailVerificationService.class),
                                mock(V2SessionService.class)
                        )
                )
                .setControllerAdvice(
                        new com.remosens.geospatials.exception.GlobalExceptionHandler(),
                        new com.remosens.geospatials.exception.v2.GlobalExceptionHandler()
                )
                .build();
    }

    @Test
    void methodNotAllowedReturns405WithV2ApiResponse() throws Exception {
        mockMvc.perform(get("/api/v2/registrations"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "POST"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "This action is not supported on this address."
                ))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").doesNotExist());
    }

    @Test
    void wrongMethodOnVerificationEndpointsReturns405WithV2ApiResponse()
            throws Exception {
        for (String path : new String[]{
                "/api/v2/email-verification/verify",
                "/api/v2/email-verification/resend"
        }) {
            mockMvc.perform(get(path))
                    .andExpect(status().isMethodNotAllowed())
                    .andExpect(header().string("Allow", "POST"))
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.message").value(
                            "This action is not supported on this address."
                    ))
                    .andExpect(jsonPath("$.data").doesNotExist());
        }
    }

    @Test
    void unsupportedMediaTypeReturns415WithV2ApiResponse() throws Exception {
        mockMvc.perform(post("/api/v2/email-verification/resend")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("person@example.com"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "Send the request as JSON."
                ))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").doesNotExist());
    }

    @Test
    void notAcceptableReturns406WithV2ApiResponse() throws Exception {
        mockMvc.perform(post("/api/v2/email-verification/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_XML)
                        .content("""
                                {
                                  "email": "person@example.com"
                                }
                                """))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "The requested response format is not supported."
                ))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").doesNotExist());
    }
}
