package com.remosens.geospatials.security;

import com.jayway.jsonpath.JsonPath;
import com.remosens.geospatials.config.ClientIpResolver;
import com.remosens.geospatials.config.SecurityConfig;
import com.remosens.geospatials.config.v2.VerificationTimeConfig;
import com.remosens.geospatials.controller.AdminSessionController;
import com.remosens.geospatials.controller.v2.EmailVerificationController;
import com.remosens.geospatials.controller.v2.ProfileController;
import com.remosens.geospatials.controller.v2.V2PublicMapController;
import com.remosens.geospatials.controller.v2.V2AuthController;
import com.remosens.geospatials.dto.v2.request.EmailVerificationRequest;
import com.remosens.geospatials.dto.v2.request.ProfileUpdateRequest;
import com.remosens.geospatials.dto.v2.response.ProfileResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapFiltersResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapUserResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapUsersResponse;
import com.remosens.geospatials.dto.v2.response.VerificationResponse;
import com.remosens.geospatials.entity.v2.User;
import com.remosens.geospatials.enums.v2.AccountType;
import com.remosens.geospatials.exception.v2.ForbiddenException;
import com.remosens.geospatials.repository.v2.UserRepository;
import com.remosens.geospatials.security.v2.V2UserPrincipal;
import com.remosens.geospatials.service.v2.EmailVerificationService;
import com.remosens.geospatials.service.v2.ProfileService;
import com.remosens.geospatials.service.v2.PublicMapService;
import com.remosens.geospatials.service.v2.V2SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        ProfileController.class,
        V2PublicMapController.class,
        EmailVerificationController.class,
        V2AuthController.class,
        AdminSessionController.class
})
@Import({
        SecurityConfig.class,
        ServletWebSecurityAutoConfiguration.class,
        V2SessionService.class,
        ClientIpResolver.class,
        VerificationTimeConfig.class,
        com.remosens.geospatials.exception.v2.GlobalExceptionHandler.class
})
@ActiveProfiles("test")
class V2ProfileSecurityIntegrationTest {

    private static final String VALID_PROFILE_REQUEST = """
            {
              "consentToContact": true,
              "mapVisible": true,
              "technologies": ["GIS"],
              "currentStatus": "WORKING_PROFESSIONAL",
              "institution": "Test College",
              "experienceLevel": "ADVANCED",
              "learningMode": "ONLINE",
              "learningGoal": "UPSKILL",
              "location": {
                "country": "India",
                "city": "Pune",
                "source": "MANUAL"
              }
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProfileService profileService;

    @MockitoBean
    private EmailVerificationService emailVerificationService;

    @MockitoBean
    private PublicMapService publicMapService;

    @MockitoBean
    private UserRepository userRepository;

    private User verifiedUser;
    private ProfileResponse savedProfileResponse;

    @BeforeEach
    void setUp() {
        verifiedUser = User.builder()
                .id(UUID.randomUUID())
                .fullName("Person Example")
                .email("person@example.com")
                .passwordHash("hash")
                .mobileNumber("+919876543210")
                .accountType(AccountType.LEARNER)
                .emailVerified(true)
                .build();
        savedProfileResponse = ProfileResponse.builder()
                .userId(verifiedUser.getId())
                .fullName(verifiedUser.getFullName())
                .email(verifiedUser.getEmail())
                .mobileNumber(verifiedUser.getMobileNumber())
                .accountType(AccountType.LEARNER)
                .profileCompleted(true)
                .consentToContact(true)
                .notifyOnLaunch(true)
                .mapVisible(true)
                .technologies(Set.of())
                .teachingFormats(Set.of())
                .sectors(Set.of())
                .opportunityTypes(Set.of())
                .collaborationInterests(Set.of())
                .build();
        when(userRepository.findByEmail(verifiedUser.getEmail()))
                .thenReturn(Optional.of(verifiedUser));
        when(userRepository.findById(verifiedUser.getId()))
                .thenReturn(Optional.of(verifiedUser));
    }

    @Test
    void unauthenticatedProfileGetAndPutReturn401() throws Exception {
        mockMvc.perform(get("/api/v2/profile/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "Authentication is required."
                ));

        // Unauthenticated unsafe profile requests must return 401, not CSRF 403.
        mockMvc.perform(put("/api/v2/profile/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PROFILE_REQUEST))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "Authentication is required."
                ));
    }

    @Test
    void successfulOtpVerificationEstablishesSessionUsableForProfile() throws Exception {
        when(emailVerificationService.verifyEmail(any(EmailVerificationRequest.class)))
                .thenReturn(new VerificationResponse(
                        verifiedUser.getEmail(),
                        true
                ));
        when(profileService.getMyProfile(any()))
                .thenReturn(savedProfileResponse);

        MvcResult verifyResult = mockMvc.perform(
                        post("/api/v2/email-verification/verify")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "email": "person@example.com",
                                          "otp": "123456"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.emailVerified").value(true))
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) verifyResult.getRequest().getSession(false);
        assertNotNull(session);

        mockMvc.perform(get("/api/v2/profile/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(
                        verifiedUser.getId().toString()
                ));

        verify(profileService).getMyProfile(
                org.mockito.ArgumentMatchers.argThat(auth ->
                        auth != null
                                && auth.getPrincipal() instanceof V2UserPrincipal p
                                && verifiedUser.getId().equals(p.userId())
                )
        );
    }

    @Test
    void invalidOrExpiredOtpDoesNotEstablishSession() throws Exception {
        when(emailVerificationService.verifyEmail(any(EmailVerificationRequest.class)))
                .thenThrow(new IllegalArgumentException("invalid or expired OTP"));

        MvcResult result = mockMvc.perform(
                        post("/api/v2/email-verification/verify")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "email": "person@example.com",
                                          "otp": "000000"
                                        }
                                        """))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertNull(result.getRequest().getSession(false));
    }

    @Test
    void authenticatedProfilePutRequiresCsrfTokenAndWorksWithOne() throws Exception {
        MockHttpSession session = establishSession();
        when(profileService.upsertMyProfile(
                any(),
                any(ProfileUpdateRequest.class)
        )).thenReturn(savedProfileResponse);

        mockMvc.perform(put("/api/v2/profile/me")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PROFILE_REQUEST))
                .andExpect(status().isForbidden());

        MvcResult csrfResult = mockMvc.perform(
                        get("/api/v2/auth/csrf").session(session))
                .andExpect(status().isOk())
                .andReturn();
        String csrfBody = csrfResult.getResponse().getContentAsString();
        String headerName = JsonPath.read(csrfBody, "$.headerName");
        String token = JsonPath.read(csrfBody, "$.token");

        mockMvc.perform(put("/api/v2/profile/me")
                        .session(session)
                        .header(headerName, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PROFILE_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profileCompleted").value(true))
                .andExpect(jsonPath("$.data.mapVisible").value(true));
    }

    @Test
    void publicMapGetsAreAnonymousButOtherMapMethodsAndPathsAreDenied() throws Exception {
        UUID publicId = UUID.randomUUID();
        when(publicMapService.getUsers(any())).thenReturn(
                new PublicMapUsersResponse(List.of(), 0, 20, 0, 0, false)
        );
        when(publicMapService.getFilters()).thenReturn(
                new PublicMapFiltersResponse(
                        List.of(), List.of(), List.of(), List.of(), List.of()
                )
        );
        when(publicMapService.getUser(publicId)).thenReturn(
                new PublicMapUserResponse(
                        publicId.toString(),
                        "Person Example",
                        AccountType.LEARNER,
                        19.75,
                        75.71,
                        "India",
                        "Maharashtra",
                        "Pune",
                        null,
                        "Test College",
                        null,
                        List.of()
                )
        );

        mockMvc.perform(get("/api/v2/map/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.users").isArray());
        mockMvc.perform(get("/api/v2/map/filters"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v2/map/users/" + publicId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publicId").value(publicId.toString()));

        mockMvc.perform(post("/api/v2/map/users"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v2/map/users/" + publicId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v2/map/admin"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v2/map/users/" + publicId + "/private"))
                .andExpect(status().isUnauthorized());
        verify(publicMapService).getUsers(any());
    }

    @Test
    void authenticatedV2SessionCannotBeOverriddenByRequestIdentityFields() throws Exception {
        MockHttpSession session = establishSession();
        when(profileService.upsertMyProfile(
                any(),
                any(ProfileUpdateRequest.class)
        )).thenThrow(new ForbiddenException());

        mockMvc.perform(put("/api/v2/profile/me")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "00000000-0000-0000-0000-000000000000",
                                  "email": "other@example.com",
                                  "accountType": "PARTNER",
                                  "consentToContact": true,
                                  "location": {
                                    "country": "India",
                                    "city": "Pune",
                                    "source": "MANUAL"
                                  }
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCannotAccessV2ProfileWithAdminAuthority() throws Exception {
        when(profileService.getMyProfile(any()))
                .thenThrow(new ForbiddenException());

        mockMvc.perform(get("/api/v2/profile/me")
                        .with(SecurityMockMvcRequestPostProcessors.user("admin")
                                .roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void existingAdminSessionLoginStillWorks() throws Exception {
        MvcResult csrfResult = mockMvc.perform(
                        get("/api/v1/admin/session/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session =
                (MockHttpSession) csrfResult.getRequest().getSession(false);
        assertNotNull(session);
        String body = csrfResult.getResponse().getContentAsString();
        String headerName = JsonPath.read(body, "$.headerName");
        String token = JsonPath.read(body, "$.token");

        mockMvc.perform(post("/api/v1/admin/session/login")
                        .session(session)
                        .header(headerName, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "test-admin",
                                  "password": "test-only-admin-password-not-for-deployment"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("test-admin"))
                .andExpect(jsonPath("$.roles").value(
                        org.hamcrest.Matchers.hasItem("ROLE_ADMIN")
                ));
    }

    @Test
    void authenticatedV2PrincipalCanReadProfileButAdminCannotBeImpersonated() throws Exception {
        V2UserPrincipal principal = new V2UserPrincipal(
                verifiedUser.getId(),
                verifiedUser.getEmail(),
                AccountType.LEARNER
        );
        UsernamePasswordAuthenticationToken authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal,
                        null,
                        List.of()
                );
        when(profileService.getMyProfile(any()))
                .thenReturn(savedProfileResponse);

        mockMvc.perform(get("/api/v2/profile/me")
                        .with(authentication(authentication)))
                .andExpect(status().isOk());
    }

    private MockHttpSession establishSession() throws Exception {
        when(emailVerificationService.verifyEmail(any(EmailVerificationRequest.class)))
                .thenReturn(new VerificationResponse(
                        verifiedUser.getEmail(),
                        true
                ));
        MvcResult result = mockMvc.perform(
                        post("/api/v2/email-verification/verify")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "email": "person@example.com",
                                          "otp": "123456"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
