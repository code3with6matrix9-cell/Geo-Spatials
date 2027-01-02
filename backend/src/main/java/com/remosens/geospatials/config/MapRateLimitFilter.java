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
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simple in-memory rate limit for the public map endpoints (legacy aggregate
 * reads and V2 public discovery reads).
 *
 * <p>The client key comes from {@link ClientIpResolver}; client-supplied
 * {@code X-Forwarded-For} is ignored unless the immediate peer is explicitly configured
 * as a trusted proxy. This remains a per-instance limit, not a distributed limiter. When
 * more than one application instance serves public traffic, the effective global limit
 * is multiplied by the instance count; a shared limiter or edge/WAF limiter is required
 * before horizontal scaling.</p>
 */
@Component
public class MapRateLimitFilter extends OncePerRequestFilter {

    private final int perMinute;
    private final int perHour;
    private final ClientIpResolver clientIpResolver;
    private final ObjectMapper objectMapper;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public MapRateLimitFilter(
            @Value("${app.map.rate-limit.per-minute:60}") int perMinute,
            @Value("${app.map.rate-limit.per-hour:600}") int perHour,
            ClientIpResolver clientIpResolver,
            ObjectMapper objectMapper) {
        this.perMinute = Math.max(1, perMinute);
        this.perHour = Math.max(1, perHour);
        this.clientIpResolver = clientIpResolver;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!"GET".equals(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        return !uri.equals("/api/v1/map/aggregates")
                && !uri.equals("/api/v1/map/filter-options")
                && !uri.equals("/api/v2/map/users")
                && !uri.startsWith("/api/v2/map/users/")
                && !uri.equals("/api/v2/map/filters");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String client = clientIpResolver.resolve(request);
        Window window = windows.computeIfAbsent(client, key -> new Window());
        long retryAfter = window.acquire(Instant.now(), perMinute, perHour);

        if (retryAfter > 0) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", Long.toString(retryAfter));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            ApiError error = ApiError.of(
                    HttpStatus.TOO_MANY_REQUESTS.value(),
                    HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase(),
                    "Too many map requests. Please wait and try again.",
                    request.getRequestURI(),
                    java.util.Map.of());
            objectMapper.writeValue(response.getOutputStream(), error);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static final class Window {
        private final Deque<Instant> minute = new ArrayDeque<>();
        private final Deque<Instant> hour = new ArrayDeque<>();

        private synchronized long acquire(Instant now, int perMinute, int perHour) {
            Instant minuteCutoff = now.minus(Duration.ofMinutes(1));
            Instant hourCutoff = now.minus(Duration.ofHours(1));
            while (!minute.isEmpty() && minute.peekFirst().isBefore(minuteCutoff)) {
                minute.pollFirst();
            }
            while (!hour.isEmpty() && hour.peekFirst().isBefore(hourCutoff)) {
                hour.pollFirst();
            }

            if (minute.size() >= perMinute || hour.size() >= perHour) {
                Instant oldest = minute.size() >= perMinute ? minute.peekFirst() : hour.peekFirst();
                if (oldest == null) {
                    return 1;
                }
                long seconds = Duration.between(now, oldest.plus(
                        minute.size() >= perMinute ? Duration.ofMinutes(1) : Duration.ofHours(1))).getSeconds();
                return Math.max(1, seconds);
            }

            minute.addLast(now);
            hour.addLast(now);
            return 0;
        }
    }
}
