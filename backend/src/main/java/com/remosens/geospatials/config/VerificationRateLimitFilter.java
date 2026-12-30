package com.remosens.geospatials.config;

import tools.jackson.databind.ObjectMapper;
import com.remosens.geospatials.response.ApiResponse;
import com.remosens.geospatials.response.ApiResponseBuilder;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * In-memory per-IP sliding-window protection for the public V2 registration and
 * email-verification endpoints.
 *
 * <p>The client address comes from {@link ClientIpResolver}. Forwarding headers are
 * ignored unless the immediate peer is configured as a trusted proxy, so callers
 * cannot bypass the limit by supplying a fake {@code X-Forwarded-For} value. The
 * action-specific windows are separate: registration flooding, OTP guessing, and
 * resend flooding each have their own limit.</p>
 *
 * <p>Endpoint matching is context-path aware and matches the exact Spring MVC
 * paths. Spring MVC does not map trailing-slash variants of these routes, so a
 * trailing slash is not rate-limited either. The tracked bucket map is bounded by
 * {@code max-buckets}; expired idle buckets are cleaned opportunistically, and when
 * the map is full a new client is rejected fail-closed with 429 until capacity is
 * available.</p>
 *
 * <p>These limits are per application instance. In a multi-instance deployment the
 * effective global limit is multiplied by the number of instances; use a shared
 * distributed limiter or an edge/WAF limiter before horizontally scaling. The
 * existing database per-token attempt limit and per-account resend history limit
 * remain in force as defense in depth.</p>
 */
@Component
public class VerificationRateLimitFilter extends OncePerRequestFilter {

    public static final String REGISTRATION_PATH = "/api/v2/registrations";
    public static final String VERIFY_PATH = "/api/v2/email-verification/verify";
    public static final String RESEND_PATH = "/api/v2/email-verification/resend";
    public static final String RATE_LIMIT_MESSAGE =
            "Too many verification requests. Please try again later.";

    static final int DEFAULT_MAX_BUCKETS = 10_000;
    static final int MAX_BUCKETS_RETRY_AFTER_SECONDS = 60;
    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final Duration CLEANUP_MIN_INTERVAL = Duration.ofSeconds(1);
    private static final long CLEANUP_EVERY_REQUESTS = 64;

    private final int registrationLimit;
    private final int verifyLimit;
    private final int resendLimit;
    private final int maxBuckets;
    private final ClientIpResolver clientIpResolver;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    /**
     * All bucket reads, writes, expiry cleanup, and capacity checks are guarded
     * by this single lock. This keeps eviction concurrency-safe: a bucket can
     * never be removed while another request is adding an attempt to it.
     */
    private final Object stateLock = new Object();
    private final Map<String, Deque<Instant>> buckets = new LinkedHashMap<>();
    private long requestCount;
    private Instant lastCleanupAt;

    public VerificationRateLimitFilter(
            @Value("${app.verification.rate-limit.registration-per-minute:10}")
            int registrationLimit,
            @Value("${app.verification.rate-limit.verify-per-minute:30}")
            int verifyLimit,
            @Value("${app.verification.rate-limit.resend-per-minute:20}")
            int resendLimit,
            @Value("${app.verification.rate-limit.max-buckets:10000}")
            int maxBuckets,
            ClientIpResolver clientIpResolver,
            ObjectMapper objectMapper,
            @Qualifier("verificationClock") Clock clock
    ) {
        this.registrationLimit = Math.max(1, registrationLimit);
        this.verifyLimit = Math.max(1, verifyLimit);
        this.resendLimit = Math.max(1, resendLimit);
        this.maxBuckets = maxBuckets > 0 ? maxBuckets : DEFAULT_MAX_BUCKETS;
        this.clientIpResolver = clientIpResolver;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return resolveAction(request) == null;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Action action = resolveAction(request);
        if (action == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String client = clientIpResolver.resolve(request);
        Instant now = clock.instant();
        String key = action.name() + "|" + client;
        long retryAfterSeconds = acquire(key, action.limit(this), now);

        if (retryAfterSeconds > 0) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader(
                    HttpHeaders.RETRY_AFTER,
                    Long.toString(retryAfterSeconds)
            );
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());

            ApiResponse<Void> body = ApiResponseBuilder.failure(
                    RATE_LIMIT_MESSAGE
            );
            objectMapper.writeValue(response.getOutputStream(), body);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private long acquire(String key, int limit, Instant now) {
        synchronized (stateLock) {
            requestCount++;
            Instant cutoff = now.minus(WINDOW);

            Deque<Instant> attempts = buckets.get(key);
            if (attempts != null) {
                purgeExpired(attempts, cutoff);
                if (attempts.isEmpty()) {
                    buckets.remove(key);
                    attempts = null;
                }
            }

            boolean cleanupDue = buckets.size() >= maxBuckets
                    || requestCount % CLEANUP_EVERY_REQUESTS == 0;
            if (cleanupDue && cleanupAllowed(now)) {
                cleanupExpiredLocked(cutoff);
                lastCleanupAt = now;
                attempts = buckets.get(key);
            }

            if (attempts == null) {
                if (buckets.size() >= maxBuckets) {
                    // Capacity is full and no expired bucket could be reclaimed.
                    // Fail closed for new clients; existing tracked clients keep
                    // their own windows and are never evicted to make room.
                    return MAX_BUCKETS_RETRY_AFTER_SECONDS;
                }
                attempts = new ArrayDeque<>();
                buckets.put(key, attempts);
            }

            if (attempts.size() >= limit) {
                Instant retryAt = attempts.peekFirst().plus(WINDOW);
                long millis = Duration.between(now, retryAt).toMillis();
                return Math.max(1, (millis + 999) / 1000);
            }

            attempts.addLast(now);
            return 0;
        }
    }

    private boolean cleanupAllowed(Instant now) {
        return lastCleanupAt == null
                || !now.isBefore(lastCleanupAt.plus(CLEANUP_MIN_INTERVAL));
    }

    private void cleanupExpiredLocked(Instant cutoff) {
        Iterator<Map.Entry<String, Deque<Instant>>> iterator =
                buckets.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Deque<Instant>> entry = iterator.next();
            Deque<Instant> attempts = entry.getValue();
            purgeExpired(attempts, cutoff);
            if (attempts.isEmpty()) {
                iterator.remove();
            }
        }
    }

    private static void purgeExpired(Deque<Instant> attempts, Instant cutoff) {
        while (!attempts.isEmpty()
                && !attempts.peekFirst().isAfter(cutoff)) {
            attempts.pollFirst();
        }
    }

    int trackedBucketCount() {
        synchronized (stateLock) {
            return buckets.size();
        }
    }

    static Action resolveAction(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return null;
        }
        return switch (pathWithinApplication(request)) {
            case REGISTRATION_PATH -> Action.REGISTRATION;
            case VERIFY_PATH -> Action.VERIFY;
            case RESEND_PATH -> Action.RESEND;
            default -> null;
        };
    }

    private static String pathWithinApplication(HttpServletRequest request) {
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

    enum Action {
        REGISTRATION,
        VERIFY,
        RESEND;

        int limit(VerificationRateLimitFilter filter) {
            return switch (this) {
                case REGISTRATION -> filter.registrationLimit;
                case VERIFY -> filter.verifyLimit;
                case RESEND -> filter.resendLimit;
            };
        }
    }
}
