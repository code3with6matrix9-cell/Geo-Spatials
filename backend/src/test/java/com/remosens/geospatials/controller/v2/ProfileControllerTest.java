package com.remosens.geospatials.controller.v2;

import com.remosens.geospatials.dto.v2.request.ProfileUpdateRequest;
import com.remosens.geospatials.dto.v2.response.LocationResponse;
import com.remosens.geospatials.dto.v2.response.ProfileResponse;
import com.remosens.geospatials.enums.LearnerStatus;
import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;
import com.remosens.geospatials.enums.v2.ProfileLocationSource;
import com.remosens.geospatials.exception.v2.ForbiddenException;
import com.remosens.geospatials.exception.v2.ProfileValidationException;
import com.remosens.geospatials.exception.v2.UnauthorizedException;
import com.remosens.geospatials.service.v2.ProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProfileControllerTest {

    private ProfileService profileService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        profileService = mock(ProfileService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ProfileController(profileService))
                .setControllerAdvice(
                        new com.remosens.geospatials.exception.GlobalExceptionHandler(),
                        new com.remosens.geospatials.exception.v2.GlobalExceptionHandler()
                )
                .build();
    }

    @Test
    void getReturnsIncompleteProfileResponseForResume() throws Exception {
        UUID userId = UUID.randomUUID();
        when(profileService.getMyProfile(any()))
                .thenReturn(ProfileResponse.builder()
                        .userId(userId)
                        .fullName("Person Example")
                        .email("person@example.com")
                        .mobileNumber("+919876543210")
                        .accountType(AccountType.LEARNER)
                        .profileCompleted(false)
                        .technologies(Set.of())
                        .teachingFormats(Set.of())
                        .sectors(Set.of())
                        .opportunityTypes(Set.of())
                        .collaborationInterests(Set.of())
                        .build());

        mockMvc.perform(get("/api/v2/profile/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value(
                        "Profile retrieved successfully"
                ))
                .andExpect(jsonPath("$.data.userId").value(userId.toString()))
                .andExpect(jsonPath("$.data.fullName").value("Person Example"))
                .andExpect(jsonPath("$.data.email").value("person@example.com"))
                .andExpect(jsonPath("$.data.accountType").value("LEARNER"))
                .andExpect(jsonPath("$.data.profileCompleted").value(false))
                .andExpect(jsonPath("$.data.technologies").isEmpty())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void putReturnsSavedProfileResponse() throws Exception {
        UUID userId = UUID.randomUUID();
        Instant timestamp = Instant.parse("2027-01-02T10:15:30Z");
        when(profileService.upsertMyProfile(any(), any(ProfileUpdateRequest.class)))
                .thenReturn(ProfileResponse.builder()
                        .userId(userId)
                        .fullName("Person Example")
                        .email("person@example.com")
                        .mobileNumber("+919876543210")
                        .accountType(AccountType.LEARNER)
                        .profileCompleted(true)
                        .createdAt(timestamp)
                        .updatedAt(timestamp)
                        .completedAt(timestamp)
                        .consentToContact(true)
                        .notifyOnLaunch(true)
                        .technologies(Set.of(Technology.GIS))
                        .location(new LocationResponse(
                                "India",
                                "Maharashtra",
                                "Pune",
                                18.52,
                                73.85,
                                10.0,
                                timestamp,
                                ProfileLocationSource.BROWSER
                        ))
                        .currentStatus(LearnerStatus.WORKING_PROFESSIONAL)
                        .institution("Test College")
                        .experienceLevel(
                                com.remosens.geospatials.enums.ExperienceLevel.ADVANCED
                        )
                        .learningMode(
                                com.remosens.geospatials.enums.LearningMode.ONLINE
                        )
                        .learningGoal(
                                com.remosens.geospatials.enums.LearningGoal.UPSKILL
                        )
                        .build());

        mockMvc.perform(put("/api/v2/profile/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "consentToContact": true,
                                  "notifyOnLaunch": true,
                                  "technologies": ["GIS"],
                                  "currentStatus": "WORKING_PROFESSIONAL",
                                  "institution": "Test College",
                                  "experienceLevel": "ADVANCED",
                                  "learningMode": "ONLINE",
                                  "learningGoal": "UPSKILL",
                                  "location": {
                                    "country": "India",
                                    "state": "Maharashtra",
                                    "city": "Pune",
                                    "latitude": 18.52,
                                    "longitude": 73.85,
                                    "accuracyMetres": 10.0,
                                    "capturedAt": "2027-01-02T10:15:30Z",
                                    "source": "BROWSER"
                                  }
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value(
                        "Profile saved successfully"
                ))
                .andExpect(jsonPath("$.data.profileCompleted").value(true))
                .andExpect(jsonPath("$.data.location.city").value("Pune"))
                .andExpect(jsonPath("$.data.location.source").value("BROWSER"))
                .andExpect(jsonPath("$.data.technologies[0]").value("GIS"))
                .andExpect(jsonPath("$.data.consentToContact").value(true));
    }

    @Test
    void putValidationRejectsMissingFieldsWithoutCallingService() throws Exception {
        mockMvc.perform(put("/api/v2/profile/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.data.consentToContact").exists())
                .andExpect(jsonPath("$.data.location").exists());

        verifyNoInteractions(profileService);
    }

    @Test
    void putRejectsInvalidEnumValue() throws Exception {
        mockMvc.perform(put("/api/v2/profile/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "consentToContact": true,
                                  "technologies": ["NOT_A_TECHNOLOGY"],
                                  "location": {
                                    "country": "India",
                                    "city": "Pune",
                                    "source": "MANUAL"
                                  }
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(content().string(containsString(
                        "Invalid request body or unsupported field value"
                )));

        verifyNoInteractions(profileService);
    }

    @Test
    void putMapsAccountSpecificValidationErrorsTo400() throws Exception {
        when(profileService.upsertMyProfile(any(), any(ProfileUpdateRequest.class)))
                .thenThrow(new ProfileValidationException(Map.of(
                        "institution",
                        "Enter your college, university or organisation",
                        "location.latitude",
                        "Latitude must be between -90 and 90"
                )));

        mockMvc.perform(put("/api/v2/profile/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "consentToContact": true,
                                  "location": {
                                    "country": "India",
                                    "city": "Pune",
                                    "source": "MANUAL"
                                  }
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.data.institution").exists())
                .andExpect(jsonPath("$.data['location.latitude']").exists());
    }

    @Test
    void mapsAuthenticationFailuresTo401And403() throws Exception {
        doThrow(new UnauthorizedException())
                .when(profileService).getMyProfile(any());

        mockMvc.perform(get("/api/v2/profile/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "Authentication is required."
                ));

        doThrow(new ForbiddenException())
                .when(profileService).getMyProfile(any());

        mockMvc.perform(get("/api/v2/profile/me"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "You are not authorized to access this resource."
                ))
                .andExpect(content().string(not(containsString("person@example.com"))));
    }

    @Test
    void unsupportedMethodsReturn405WithV2ApiResponse() throws Exception {
        mockMvc.perform(post("/api/v2/profile/me"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "GET, PUT"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "This action is not supported on this address."
                ));
    }

    @Test
    void profileResponseDoesNotExposePasswordOrInternalHashes() throws Exception {
        when(profileService.getMyProfile(any()))
                .thenReturn(ProfileResponse.builder()
                        .userId(UUID.randomUUID())
                        .fullName("Person Example")
                        .email("person@example.com")
                        .mobileNumber("+919876543210")
                        .accountType(AccountType.LEARNER)
                        .profileCompleted(false)
                        .build());

        mockMvc.perform(get("/api/v2/profile/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.sessionId").doesNotExist());
    }
}
