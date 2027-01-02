package com.remosens.geospatials.controller.v2;

import com.remosens.geospatials.dto.CsrfTokenResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Bootstrap endpoint for the V2 browser session CSRF token. It does not
 * authenticate a user; the authenticated V2 session is established only after
 * successful email OTP verification.
 */
@RestController
@RequestMapping("/api/v2/auth")
public class V2AuthController {

    private final CsrfTokenRepository csrfTokenRepository;

    public V2AuthController(CsrfTokenRepository csrfTokenRepository) {
        this.csrfTokenRepository = csrfTokenRepository;
    }

    @GetMapping("/csrf")
    public ResponseEntity<CsrfTokenResponse> csrf(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        request.getSession(true);
        CsrfToken token = csrfTokenRepository.loadToken(request);
        if (token == null) {
            token = csrfTokenRepository.generateToken(request);
            csrfTokenRepository.saveToken(token, request, response);
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new CsrfTokenResponse(
                        token.getHeaderName(),
                        token.getParameterName(),
                        token.getToken()
                ));
    }
}
