package com.remosens.geospatials.service.v2;

import com.remosens.geospatials.entity.v2.User;
import com.remosens.geospatials.enums.v2.AccountType;
import com.remosens.geospatials.exception.v2.ForbiddenException;
import com.remosens.geospatials.exception.v2.UnauthorizedException;
import com.remosens.geospatials.repository.v2.UserRepository;
import com.remosens.geospatials.security.v2.V2UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/**
 * Creates and resolves the server-side V2 user session.
 *
 * <p>The authenticated principal carries only the V2 user id, email and
 * account type. Every later profile request reloads the user from the database
 * and re-checks {@code email_verified}, so neither request parameters nor
 * frontend-supplied identity fields are trusted.</p>
 */
@Service
public class V2SessionService {

    private static final String ROLE_V2_USER = "ROLE_V2_USER";
    private static final String INVALID_CREDENTIALS =
            "Authentication is required.";

    private final UserRepository userRepository;
    private final SecurityContextRepository securityContextRepository;
    private final CsrfTokenRepository csrfTokenRepository;

    public V2SessionService(
            UserRepository userRepository,
            SecurityContextRepository securityContextRepository,
            CsrfTokenRepository csrfTokenRepository
    ) {
        this.userRepository = userRepository;
        this.securityContextRepository = securityContextRepository;
        this.csrfTokenRepository = csrfTokenRepository;
    }

    /**
     * Establishes the session only after email verification has committed.
     * Rotates the session id and CSRF token to prevent session fixation.
     */
    @Transactional(readOnly = true)
    public V2UserPrincipal establishSessionForVerifiedEmail(
            String verifiedEmail,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        if (verifiedEmail == null || verifiedEmail.isBlank()) {
            throw new ForbiddenException();
        }

        String normalizedEmail = verifiedEmail.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(ForbiddenException::new);
        if (!user.isEmailVerified()) {
            throw new ForbiddenException();
        }

        V2UserPrincipal principal = new V2UserPrincipal(
                user.getId(),
                user.getEmail(),
                user.getAccountType()
        );
        Authentication authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal,
                        null,
                        List.of(new SimpleGrantedAuthority(ROLE_V2_USER))
                );

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        HttpSession session = request.getSession(true);
        request.changeSessionId();
        securityContextRepository.saveContext(context, request, response);
        rotateCsrfToken(request, response);

        return principal;
    }

    /**
     * Resolves the authenticated V2 user from the server-side principal and
     * verifies that the persisted account still has a verified email.
     */
    @Transactional(readOnly = true)
    public User resolveVerifiedUser(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || authentication.getPrincipal() == null) {
            throw new UnauthorizedException();
        }

        Object principal = authentication.getPrincipal();
        if (!(principal instanceof V2UserPrincipal v2Principal)) {
            throw new ForbiddenException();
        }

        User user = userRepository.findById(v2Principal.userId())
                .orElseThrow(ForbiddenException::new);
        if (!user.isEmailVerified()) {
            throw new ForbiddenException();
        }
        return user;
    }

    private void rotateCsrfToken(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        csrfTokenRepository.saveToken(null, request, response);
        CsrfToken token = csrfTokenRepository.generateToken(request);
        csrfTokenRepository.saveToken(token, request, response);
    }
}
