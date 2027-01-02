package com.remosens.geospatials.service.v2;

import com.remosens.geospatials.entity.v2.User;
import com.remosens.geospatials.enums.v2.AccountType;
import com.remosens.geospatials.exception.v2.ForbiddenException;
import com.remosens.geospatials.exception.v2.UnauthorizedException;
import com.remosens.geospatials.repository.v2.UserRepository;
import com.remosens.geospatials.security.v2.V2UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class V2SessionServiceTest {

    @Mock
    private UserRepository userRepository;

    private HttpSessionSecurityContextRepository securityContextRepository;
    private HttpSessionCsrfTokenRepository csrfTokenRepository;
    private V2SessionService service;

    @BeforeEach
    void setUp() {
        securityContextRepository = new HttpSessionSecurityContextRepository();
        csrfTokenRepository = new HttpSessionCsrfTokenRepository();
        service = new V2SessionService(
                userRepository,
                securityContextRepository,
                csrfTokenRepository
        );
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void verifiedEmailEstablishesAuthenticatedHttpSessionAndRotatesSessionAndCsrf() {
        User user = user(AccountType.LEARNER, true);
        when(userRepository.findByEmail(user.getEmail()))
                .thenReturn(Optional.of(user));

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockHttpSession initialSession = new MockHttpSession();
        request.setSession(initialSession);
        CsrfToken oldToken = csrfTokenRepository.generateToken(request);
        csrfTokenRepository.saveToken(oldToken, request, response);
        String oldSessionId = initialSession.getId();

        V2UserPrincipal principal = service.establishSessionForVerifiedEmail(
                "person@example.com",
                request,
                response
        );

        assertEquals(user.getId(), principal.userId());
        assertEquals(user.getEmail(), principal.email());
        assertEquals(AccountType.LEARNER, principal.accountType());

        MockHttpSession session = (MockHttpSession) request.getSession(false);
        assertNotNull(session);
        assertNotEquals(oldSessionId, session.getId());

        SecurityContext loaded = securityContextRepository
                .loadDeferredContext(request)
                .get();
        assertNotNull(loaded);
        assertNotNull(loaded.getAuthentication());
        assertInstanceOf(V2UserPrincipal.class,
                loaded.getAuthentication().getPrincipal());
        assertEquals(principal, loaded.getAuthentication().getPrincipal());

        CsrfToken newToken = csrfTokenRepository.loadToken(request);
        assertNotNull(newToken);
        assertNotEquals(oldToken.getToken(), newToken.getToken());
    }

    @Test
    void unverifiedEmailDoesNotCreateSession() {
        User user = user(AccountType.TRAINER, false);
        when(userRepository.findByEmail(user.getEmail()))
                .thenReturn(Optional.of(user));
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThrows(
                ForbiddenException.class,
                () -> service.establishSessionForVerifiedEmail(
                        user.getEmail(),
                        request,
                        response
                )
        );

        assertNull(request.getSession(false));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void unknownEmailDoesNotCreateSession() {
        when(userRepository.findByEmail("missing@example.com"))
                .thenReturn(Optional.empty());
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThrows(
                ForbiddenException.class,
                () -> service.establishSessionForVerifiedEmail(
                        "missing@example.com",
                        request,
                        response
                )
        );

        assertNull(request.getSession(false));
    }

    @Test
    void resolveRejectsMissingAnonymousAndNonV2Principals() {
        assertThrows(
                UnauthorizedException.class,
                () -> service.resolveVerifiedUser(null)
        );

        AnonymousAuthenticationToken anonymous =
                new AnonymousAuthenticationToken(
                        "key",
                        "anonymousUser",
                        AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")
                );
        assertThrows(
                UnauthorizedException.class,
                () -> service.resolveVerifiedUser(anonymous)
        );

        UsernamePasswordAuthenticationToken admin =
                UsernamePasswordAuthenticationToken.authenticated(
                        "admin",
                        null,
                        AuthorityUtils.createAuthorityList("ROLE_ADMIN")
                );
        assertThrows(
                ForbiddenException.class,
                () -> service.resolveVerifiedUser(admin)
        );
    }

    @Test
    void resolveReloadsUserAndRejectsUnverifiedOrMissingRows() {
        UUID userId = UUID.randomUUID();
        V2UserPrincipal principal = new V2UserPrincipal(
                userId,
                "person@example.com",
                AccountType.LEARNER
        );
        UsernamePasswordAuthenticationToken authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal,
                        null,
                        List.of()
                );

        when(userRepository.findById(userId)).thenReturn(Optional.empty());
        assertThrows(
                ForbiddenException.class,
                () -> service.resolveVerifiedUser(authentication)
        );

        User unverified = user(AccountType.PARTNER, false);
        when(userRepository.findById(userId)).thenReturn(Optional.of(unverified));
        assertThrows(
                ForbiddenException.class,
                () -> service.resolveVerifiedUser(authentication)
        );

        User persisted = user(AccountType.ACADEMIA, true);
        when(userRepository.findById(userId)).thenReturn(Optional.of(persisted));
        User resolved = service.resolveVerifiedUser(authentication);
        assertEquals(persisted, resolved);
        assertEquals(AccountType.ACADEMIA, resolved.getAccountType());
    }

    private static User user(AccountType accountType, boolean verified) {
        return User.builder()
                .id(UUID.randomUUID())
                .fullName("Person Example")
                .email("person@example.com")
                .passwordHash("hash")
                .mobileNumber("+919876543210")
                .accountType(accountType)
                .emailVerified(verified)
                .build();
    }
}
