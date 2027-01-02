package com.remosens.geospatials.config;

import com.remosens.geospatials.response.ApiResponseBuilder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.util.matcher.RequestMatcher;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService adminUserDetailsService(
            PasswordEncoder passwordEncoder,
            @Value("${app.security.admin.username}") String username,
            @Value("${app.security.admin.password}") String password) {

        if (username == null || username.isBlank() || password == null || password.length() < 16) {
            throw new IllegalStateException(
                    "Set ADMIN_USERNAME and ADMIN_PASSWORD; ADMIN_PASSWORD must contain at least 16 characters.");
        }

        var admin = User.withUsername(username.trim())
                .password(passwordEncoder.encode(password))
                .roles("ADMIN")
                .build();

        return new InMemoryUserDetailsManager(admin);
    }

    @Bean
    AuthenticationManager authenticationManager(
            UserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder) {

        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    /**
     * Session-backed browser admin authentication. The same repository is used by the
     * CSRF filter and by the admin session controller.
     */
    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository,
            CsrfTokenRepository csrfTokenRepository,
            ObjectMapper objectMapper) throws Exception {

        CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();

        return http
                // Unsafe admin routes always require CSRF. Authenticated V2 profile
                // writes require CSRF as well; unauthenticated profile writes skip the
                // CSRF filter so authorization can return the required HTTP 401.
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(csrfRequestHandler)
                        .requireCsrfProtectionMatcher(new SessionCsrfRequestMatcher()))
                .cors(Customizer.withDefaults())
                .securityContext(context -> context
                        .securityContextRepository(securityContextRepository))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation(fixation -> fixation.changeSessionId()))
                .authenticationManager(authenticationManager)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) ->
                                writeSecurityError(
                                        response,
                                        objectMapper,
                                        HttpStatus.UNAUTHORIZED,
                                        "Authentication is required."
                                ))
                        .accessDeniedHandler((request, response, exception) ->
                                writeSecurityError(
                                        response,
                                        objectMapper,
                                        HttpStatus.FORBIDDEN,
                                        "You are not authorized to access this resource."
                                )))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/v1/gallery/**").permitAll()
                        .requestMatchers("/api/v1/registrations/**").permitAll()
                        // The browser session bootstrap endpoints are public, but login
                        // itself is CSRF-protected by SessionCsrfRequestMatcher.
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/session/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/session/login").permitAll()
                        // Public map reads are explicitly GET-only.
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/map/aggregates",
                                "/api/v1/map/filter-options").permitAll()
                        // The one-time consent confirmation is token-authorized.
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/map/consent-links/confirm").permitAll()
                        // No other map method or path is public.
                        .requestMatchers("/api/v1/map/**").denyAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        // V2 public map reads are explicitly GET-only and expose
                        // only opted-in, privacy-safe approximate data.
                        .requestMatchers(HttpMethod.GET,
                                "/api/v2/map/users",
                                "/api/v2/map/filters",
                                "/api/v2/map/users/*").permitAll()
                        // No other V2 map method or path is public.
                        .requestMatchers("/api/v2/map/**").denyAll()
                        // V2 profile APIs require an authenticated session established
                        // after successful email verification.
                        .requestMatchers("/api/v2/profile/**").authenticated()
                        .anyRequest().permitAll())
                .httpBasic(Customizer.withDefaults())
                .logout(AbstractHttpConfigurer::disable)
                .build();
    }

    private static void writeSecurityError(
            HttpServletResponse response,
            ObjectMapper objectMapper,
            HttpStatus status,
            String message
    ) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(
                response.getOutputStream(),
                ApiResponseBuilder.failure(message)
        );
    }

    /**
     * CSRF applies to unsafe admin requests, including login/logout, and to
     * authenticated unsafe V2 profile requests. Public registration, OTP,
     * gallery and token-gated consent endpoints remain CSRF-exempt, preserving
     * their existing contracts. Unauthenticated V2 profile writes are left for
     * authorization to reject with HTTP 401.
     */
    private static final class SessionCsrfRequestMatcher
            implements RequestMatcher {

        @Override
        public boolean matches(HttpServletRequest request) {
            String method = request.getMethod().toUpperCase(Locale.ROOT);
            if ("GET".equals(method)
                    || "HEAD".equals(method)
                    || "OPTIONS".equals(method)
                    || "TRACE".equals(method)) {
                return false;
            }
            String path = pathWithinApplication(request);
            if (path.startsWith("/api/v1/admin/")) {
                return true;
            }
            if (!path.startsWith("/api/v2/profile/")) {
                return false;
            }
            Authentication authentication =
                    SecurityContextHolder.getContext().getAuthentication();
            return authentication != null
                    && authentication.isAuthenticated()
                    && !(authentication instanceof AnonymousAuthenticationToken);
        }

        private static String pathWithinApplication(
                HttpServletRequest request
        ) {
            String requestUri = request.getRequestURI();
            if (requestUri == null) {
                return "";
            }
            String contextPath = request.getContextPath();
            if (contextPath == null
                    || contextPath.isEmpty()
                    || "/".equals(contextPath)) {
                return requestUri;
            }
            if (requestUri.equals(contextPath)) {
                return "/";
            }
            if (requestUri.startsWith(contextPath + "/")) {
                return requestUri.substring(contextPath.length());
            }
            return requestUri;
        }
    }
}
