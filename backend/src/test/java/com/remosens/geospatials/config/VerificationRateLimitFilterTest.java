package com.remosens.geospatials.config;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VerificationRateLimitFilterTest {

    private static final Instant START =
            Instant.parse("2026-01-15T10:00:00Z");

    @Test
    void registrationBoundaryReturns429WithSafeV2ApiResponse() throws Exception {
        VerificationRateLimitFilter filter = filter(
                2, 5, 5, 100, "", Clock.fixed(START, ZoneOffset.UTC)
        );

        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.10", null
        ).getStatus());
        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.10", null
        ).getStatus());

        MockHttpServletResponse limited = invoke(
                filter,
                "POST",
                "/api/v2/registrations",
                "203.0.113.10",
                null
        );

        assertEquals(429, limited.getStatus());
        assertNotNull(limited.getHeader(HttpHeaders.RETRY_AFTER));
        assertTrue(limited.getContentType().startsWith(
                MediaType.APPLICATION_JSON_VALUE
        ));
        String body = limited.getContentAsString();
        assertTrue(body.contains("\"success\":false"));
        assertTrue(body.contains(
                "Too many verification requests. Please try again later."
        ));
        assertTrue(body.contains("\"timestamp\""));
        assertNull(limited.getHeader("X-Account-Existence"));
    }

    @Test
    void busyRegistrationIpDoesNotConsumeVerifyOrResendWindows() throws Exception {
        VerificationRateLimitFilter filter = filter(
                1, 1, 1, 100, "", Clock.fixed(START, ZoneOffset.UTC)
        );

        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.11", null
        ).getStatus());
        assertEquals(429, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.11", null
        ).getStatus());

        assertEquals(200, invoke(
                filter,
                "POST",
                "/api/v2/email-verification/verify",
                "203.0.113.11",
                null
        ).getStatus());
        assertEquals(429, invoke(
                filter,
                "POST",
                "/api/v2/email-verification/verify",
                "203.0.113.11",
                null
        ).getStatus());

        assertEquals(200, invoke(
                filter,
                "POST",
                "/api/v2/email-verification/resend",
                "203.0.113.11",
                null
        ).getStatus());
        assertEquals(429, invoke(
                filter,
                "POST",
                "/api/v2/email-verification/resend",
                "203.0.113.11",
                null
        ).getStatus());
    }

    @Test
    void separateClientsHaveIndependentWindows() throws Exception {
        VerificationRateLimitFilter filter = filter(
                1, 5, 5, 100, "", Clock.fixed(START, ZoneOffset.UTC)
        );

        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "10.0.0.1", null
        ).getStatus());
        assertEquals(429, invoke(
                filter, "POST", "/api/v2/registrations", "10.0.0.1", null
        ).getStatus());
        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "10.0.0.2", null
        ).getStatus());
    }

    @Test
    void spoofedForwardedHeadersDoNotBypassTheLimit() throws Exception {
        VerificationRateLimitFilter filter = filter(
                1, 5, 5, 100, "", Clock.fixed(START, ZoneOffset.UTC)
        );

        assertEquals(200, invoke(
                filter,
                "POST",
                "/api/v2/registrations",
                "203.0.113.9",
                "198.51.100.1"
        ).getStatus());
        MockHttpServletResponse second = invoke(
                filter,
                "POST",
                "/api/v2/registrations",
                "203.0.113.9",
                "198.51.100.2"
        );

        assertEquals(429, second.getStatus());
        assertNull(second.getHeader("Set-Cookie"));
    }

    @Test
    void trustedProxyUsesTheForwardedClientAddressFromMultipleHeaderLines()
            throws Exception {
        VerificationRateLimitFilter filter = filter(
                1, 5, 5, 100, "10.0.0.0/8",
                Clock.fixed(START, ZoneOffset.UTC)
        );

        assertEquals(200, invokeWithHeaders(
                filter,
                "POST",
                "/api/v2/registrations",
                "10.0.0.5",
                List.of("198.51.100.7", "10.0.0.6")
        ).getStatus());
        // The right-most untrusted hop is still 198.51.100.7 from the
        // wire-ordered lines, so a second apparent client is allowed.
        assertEquals(200, invoke(
                filter,
                "POST",
                "/api/v2/registrations",
                "10.0.0.5",
                "198.51.100.8"
        ).getStatus());
        assertEquals(429, invokeWithHeaders(
                filter,
                "POST",
                "/api/v2/registrations",
                "10.0.0.5",
                List.of("198.51.100.7", "10.0.0.6")
        ).getStatus());
    }

    @Test
    void malformedForwardedIpFallsBackToTrustedPeerBucket() throws Exception {
        VerificationRateLimitFilter filter = filter(
                1, 5, 5, 100, "10.0.0.0/8",
                Clock.fixed(START, ZoneOffset.UTC)
        );

        assertEquals(200, invoke(
                filter,
                "POST",
                "/api/v2/registrations",
                "10.0.0.5",
                "999.1.1.1"
        ).getStatus());
        // Both requests fall back to the same trusted peer bucket.
        assertEquals(429, invoke(
                filter,
                "POST",
                "/api/v2/registrations",
                "10.0.0.5",
                null
        ).getStatus());
    }

    @Test
    void contextPathIsStrippedBeforeEndpointMatching() throws Exception {
        VerificationRateLimitFilter filter = filter(
                1, 5, 5, 100, "", Clock.fixed(START, ZoneOffset.UTC)
        );

        MockHttpServletRequest request = request(
                "POST",
                "/backend/api/v2/registrations",
                "203.0.113.40"
        );
        request.setContextPath("/backend");

        MockHttpServletResponse first = new MockHttpServletResponse();
        filter.doFilter(request, first, new MockFilterChain());
        assertEquals(200, first.getStatus());

        MockHttpServletResponse second = new MockHttpServletResponse();
        filter.doFilter(request, second, new MockFilterChain());
        assertEquals(429, second.getStatus());
    }

    @Test
    void trailingSlashAndUnrelatedPathsMatchSpringMvcExactPathBehavior()
            throws Exception {
        VerificationRateLimitFilter filter = filter(
                1, 1, 1, 100, "", Clock.fixed(START, ZoneOffset.UTC)
        );

        for (int index = 0; index < 3; index++) {
            assertEquals(200, invoke(
                    filter,
                    "POST",
                    "/api/v2/registrations/",
                    "203.0.113.50",
                    null
            ).getStatus());
            assertEquals(200, invoke(
                    filter,
                    "POST",
                    "/legacy/api/v2/registrations",
                    "203.0.113.50",
                    null
            ).getStatus());
        }
        assertEquals(0, filter.trackedBucketCount());
    }

    @Test
    void windowExpiresAfterOneMinute() throws Exception {
        MutableClock clock = new MutableClock(START);
        VerificationRateLimitFilter filter = filter(
                1, 5, 5, 100, "", clock
        );

        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.20", null
        ).getStatus());
        assertEquals(429, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.20", null
        ).getStatus());

        clock.advance(Duration.ofMinutes(1));

        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.20", null
        ).getStatus());
    }

    @Test
    void trackedBucketsAreBoundedAndFullCapacityFailsClosed() throws Exception {
        MutableClock clock = new MutableClock(START);
        VerificationRateLimitFilter filter = filter(
                1, 5, 5, 2, "", clock
        );

        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.1", null
        ).getStatus());
        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.2", null
        ).getStatus());
        assertEquals(2, filter.trackedBucketCount());

        MockHttpServletResponse capacityRejected = invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.3", null
        );
        assertEquals(429, capacityRejected.getStatus());
        assertEquals(
                String.valueOf(
                        VerificationRateLimitFilter.MAX_BUCKETS_RETRY_AFTER_SECONDS
                ),
                capacityRejected.getHeader(HttpHeaders.RETRY_AFTER)
        );
        assertEquals(2, filter.trackedBucketCount());

        // Existing tracked clients are not evicted to admit a new one.
        assertEquals(429, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.1", null
        ).getStatus());
        assertEquals(2, filter.trackedBucketCount());

        clock.advance(Duration.ofMinutes(1));

        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.3", null
        ).getStatus());
        assertEquals(1, filter.trackedBucketCount());
    }

    @Test
    void cleanupRemovesOnlyExpiredIdleBucketsWhenCapacityIsNeeded()
            throws Exception {
        MutableClock clock = new MutableClock(START);
        VerificationRateLimitFilter filter = filter(
                1, 5, 5, 2, "", clock
        );

        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.1", null
        ).getStatus());

        clock.advance(Duration.ofSeconds(30));
        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.2", null
        ).getStatus());
        assertEquals(2, filter.trackedBucketCount());

        // At t0+61s the first bucket is expired but the second is still active.
        clock.advance(Duration.ofSeconds(31));
        assertEquals(200, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.3", null
        ).getStatus());
        assertEquals(2, filter.trackedBucketCount());

        // The active second client still has its window and is tracked.
        assertEquals(429, invoke(
                filter, "POST", "/api/v2/registrations", "203.0.113.2", null
        ).getStatus());
    }

    @Test
    void nonPostAndUnrelatedRequestsAreNotLimited() throws Exception {
        VerificationRateLimitFilter filter = filter(
                1, 1, 1, 100, "", Clock.fixed(START, ZoneOffset.UTC)
        );

        assertEquals(200, invoke(
                filter, "GET", "/api/v2/registrations", "203.0.113.30", null
        ).getStatus());
        assertEquals(200, invoke(
                filter, "GET", "/api/v2/registrations", "203.0.113.30", null
        ).getStatus());
        assertEquals(200, invoke(
                filter,
                "POST",
                "/api/v2/other-endpoint",
                "203.0.113.30",
                null
        ).getStatus());
        assertEquals(200, invoke(
                filter,
                "POST",
                "/api/v2/other-endpoint",
                "203.0.113.30",
                null
        ).getStatus());
        assertEquals(0, filter.trackedBucketCount());
    }

    @Test
    void concurrentRequestsNeverExceedBucketCapacityOrLoseLimitEnforcement()
            throws Exception {
        VerificationRateLimitFilter filter = filter(
                1, 1, 1, 25, "", Clock.fixed(START, ZoneOffset.UTC)
        );
        int threads = 12;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<List<Integer>>> futures = new ArrayList<>();
            for (int thread = 0; thread < threads; thread++) {
                final int threadIndex = thread;
                futures.add(executor.submit(() -> {
                    start.await();
                    List<Integer> statuses = new ArrayList<>();
                    for (int iteration = 0; iteration < 20; iteration++) {
                        String client = "198.51.100."
                                + ((threadIndex * 3 + iteration) % 60);
                        statuses.add(invoke(
                                filter,
                                "POST",
                                "/api/v2/registrations",
                                client,
                                null
                        ).getStatus());
                        assertTrue(filter.trackedBucketCount() <= 25);
                    }
                    return statuses;
                }));
            }
            start.countDown();
            for (Future<List<Integer>> future : futures) {
                List<Integer> statuses = future.get(20, TimeUnit.SECONDS);
                for (Integer status : statuses) {
                    assertTrue(status == 200 || status == 429);
                }
            }
            assertTrue(filter.trackedBucketCount() <= 25);
        } finally {
            executor.shutdownNow();
        }
    }

    private static VerificationRateLimitFilter filter(
            int registrationLimit,
            int verifyLimit,
            int resendLimit,
            int maxBuckets,
            String trustedProxies,
            Clock clock
    ) {
        return new VerificationRateLimitFilter(
                registrationLimit,
                verifyLimit,
                resendLimit,
                maxBuckets,
                new ClientIpResolver(trustedProxies),
                new ObjectMapper(),
                clock
        );
    }

    private MockHttpServletResponse invoke(
            VerificationRateLimitFilter filter,
            String method,
            String path,
            String remoteAddr,
            String forwardedFor
    ) throws Exception {
        List<String> headers = forwardedFor == null
                ? List.of()
                : List.of(forwardedFor);
        return invokeWithHeaders(
                filter,
                method,
                path,
                remoteAddr,
                headers
        );
    }

    private MockHttpServletResponse invokeWithHeaders(
            VerificationRateLimitFilter filter,
            String method,
            String path,
            String remoteAddr,
            List<String> forwardedForHeaders
    ) throws Exception {
        MockHttpServletRequest request = request(method, path, remoteAddr);
        for (String forwardedFor : forwardedForHeaders) {
            request.addHeader("X-Forwarded-For", forwardedFor);
            request.addHeader("Forwarded", "for=" + forwardedFor);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        if (response.getStatus() == 429) {
            assertNull(chain.getRequest());
        } else {
            assertNotNull(chain.getRequest());
        }
        return response;
    }

    private static MockHttpServletRequest request(
            String method,
            String path,
            String remoteAddress
    ) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(remoteAddress);
        return request;
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
