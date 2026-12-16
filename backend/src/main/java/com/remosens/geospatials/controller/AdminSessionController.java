package com.remosens.geospatials.controller;

import com.remosens.geospatials.dto.AdminLoginRequest;
import com.remosens.geospatials.dto.AdminSessionResponse;
import com.remosens.geospatials.dto.CsrfTokenResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Browser-oriented administrator session bootstrap.
 *
 * <p>The API still accepts HTTP Basic for read-only machine clients, but browser writes
 * use a session cookie and a CSRF token. The CSRF endpoint creates a session and returns
 * the token. Login rotates the session id and the CSRF token. Logout invalidates the
 * session. The CSRF token is stored server-side; no token is returned by the write
 * endpoints except the manual consent-delivery path, which is disabled by default.</p>
 */
@RestController
@RequestMapping("/api/v1/admin/session")
@RequiredArgsConstructor
public class AdminSessionController {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final CsrfTokenRepository csrfTokenRepository;

    @GetMapping("/csrf")
    public ResponseEntity<CsrfTokenResponse> csrf(
            HttpServletRequest request,
            HttpServletResponse response) {

        // Ensure the session exists before the browser sends the login request.
        request.getSession(true);
        CsrfToken token = csrfTokenRepository.loadToken(request);
        if (token == null) {
            token = csrfTokenRepository.generateToken(request);
            csrfTokenRepository.saveToken(token, request, response);
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(csrfResponse(token));
    }

    @PostMapping("/login")
    public ResponseEntity<AdminSessionResponse> login(
            @Valid @RequestBody AdminLoginRequest requestBody,
            HttpServletRequest request,
            HttpServletResponse response) {

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        requestBody.username(), requestBody.password()));

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        request.getSession(true);
        request.changeSessionId();
        securityContextRepository.saveContext(context, request, response);

        // The pre-login CSRF token must not remain valid after privilege elevation.
        CsrfToken csrf = rotateCsrfToken(request, response);

        List<String> roles = authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .sorted()
                .toList();

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new AdminSessionResponse(
                        authentication.getName(),
                        roles,
                        csrfResponse(csrf)));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    private CsrfToken rotateCsrfToken(HttpServletRequest request, HttpServletResponse response) {
        csrfTokenRepository.saveToken(null, request, response);
        CsrfToken token = csrfTokenRepository.generateToken(request);
        csrfTokenRepository.saveToken(token, request, response);
        return token;
    }

    private static CsrfTokenResponse csrfResponse(CsrfToken token) {
        return new CsrfTokenResponse(
                token.getHeaderName(),
                token.getParameterName(),
                token.getToken());
    }
}
