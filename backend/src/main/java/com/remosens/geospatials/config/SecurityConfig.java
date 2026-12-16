package com.remosens.geospatials.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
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
            CsrfTokenRepository csrfTokenRepository) throws Exception {

        CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();

        return http
                // Browser admin writes are CSRF-protected. Public registration, gallery
                // reads and the token-authorized consent confirmation keep their existing
                // contracts because the matcher is scoped to /api/v1/admin/**. All admin
                // writes, including session login/logout, still require a valid token.
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(csrfRequestHandler)
                        .requireCsrfProtectionMatcher(new AdminCsrfRequestMatcher()))
                .cors(Customizer.withDefaults())
                .securityContext(context -> context
                        .securityContextRepository(securityContextRepository))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation(fixation -> fixation.changeSessionId()))
                .authenticationManager(authenticationManager)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/v1/gallery/**").permitAll()
                        .requestMatchers("/api/v1/registrations/**").permitAll()
                        // The browser session bootstrap endpoints are public, but login
                        // itself is CSRF-protected by AdminCsrfRequestMatcher.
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
                        .anyRequest().permitAll())
                .httpBasic(Customizer.withDefaults())
                .logout(AbstractHttpConfigurer::disable)
                .build();
    }

    /**
     * CSRF applies to unsafe admin requests, including login/logout. It deliberately does
     * not apply to public registration/gallery APIs or the token-gated consent confirm
     * endpoint, preserving their existing contracts.
     */
    private static final class AdminCsrfRequestMatcher implements RequestMatcher {

        @Override
        public boolean matches(HttpServletRequest request) {
            String method = request.getMethod().toUpperCase(Locale.ROOT);
            if ("GET".equals(method)
                    || "HEAD".equals(method)
                    || "OPTIONS".equals(method)
                    || "TRACE".equals(method)) {
                return false;
            }
            return request.getRequestURI().startsWith("/api/v1/admin/");
        }
    }
}
