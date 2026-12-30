package com.remosens.geospatials.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * One concise log line per API request: method, path, status and duration.
 * Request bodies, origins, and dynamic identifiers are not logged.
 */
@Slf4j
@Component
public class ApiRequestLoggingFilter extends OncePerRequestFilter {

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        long start = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long durationMs = (System.nanoTime() - start) / 1_000_000;
            String line = request.getMethod() + " " + safePath(request.getRequestURI())
                    + " -> " + response.getStatus()
                    + " (" + durationMs + " ms)";
            if (response.getStatus() >= 500) {
                log.error("API request failed: {}", line);
            } else {
                log.info("API request: {}", line);
            }
        }
    }

    private static String safePath(String path) {
        return path
                .replaceAll("/[0-9a-fA-F-]{36}(?=/|$)", "/{id}")
                .replaceAll("/[^/]*(?:%40|@)[^/]*(?=/|$)", "/{value}")
                .replaceAll("/[A-Za-z0-9_-]{32,}(?=/|$)", "/{value}");
    }
}
