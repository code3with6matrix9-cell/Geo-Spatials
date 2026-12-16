package com.remosens.geospatials.config;

import tools.jackson.databind.ObjectMapper;
import com.remosens.geospatials.dto.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Defense-in-depth origin/referer check for browser writes to administrative routes.
 *
 * <p>CSRF tokens are the primary protection. This filter additionally rejects a
 * state-changing admin request when the browser supplies an {@code Origin} that is not
 * an allowed frontend origin. If {@code Origin} is absent but {@code Referer} is present,
 * the referer's origin is checked instead. A request with neither header is allowed to
 * pass because non-browser API clients do not necessarily send them; those requests
 * still require authentication and a valid CSRF token.</p>
 */
@Component
public class AdminWriteOriginFilter extends OncePerRequestFilter {

    private final Set<String> allowedOrigins;
    private final ObjectMapper objectMapper;

    public AdminWriteOriginFilter(
            @Value("${app.cors.allowed-origins}") String[] allowedOrigins,
            ObjectMapper objectMapper) {
        this.allowedOrigins = Arrays.stream(allowedOrigins)
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String method = request.getMethod();
        boolean safeMethod = "GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method);
        return safeMethod || !request.getRequestURI().startsWith("/api/v1/admin/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String sourceOrigin = request.getHeader("Origin");
        if (sourceOrigin == null || sourceOrigin.isBlank()) {
            sourceOrigin = originFromReferer(request.getHeader("Referer"));
            if (sourceOrigin == INVALID_ORIGIN) {
                reject(request, response);
                return;
            }
        }

        if (sourceOrigin != null && !sourceOrigin.isBlank()
                && !allowedOrigins.contains(sourceOrigin)) {
            reject(request, response);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static final String INVALID_ORIGIN = "\u0000invalid";

    private static String originFromReferer(String referer) {
        if (referer == null || referer.isBlank()) {
            return null;
        }
        try {
            URI uri = new URI(referer);
            if (uri.getScheme() == null || uri.getHost() == null) {
                return INVALID_ORIGIN;
            }
            int port = uri.getPort();
            String authority = port == -1 ? uri.getHost() : uri.getHost() + ":" + port;
            return uri.getScheme() + "://" + authority;
        } catch (URISyntaxException ex) {
            return INVALID_ORIGIN;
        }
    }

    private void reject(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiError error = ApiError.of(
                HttpStatus.FORBIDDEN.value(),
                HttpStatus.FORBIDDEN.getReasonPhrase(),
                "This administrative request origin is not allowed.",
                request.getRequestURI(),
                java.util.Map.of());
        objectMapper.writeValue(response.getOutputStream(), error);
    }
}
