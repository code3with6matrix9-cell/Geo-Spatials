package com.remosens.geospatials.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class MapRateLimitFilterTest {

    private static MapRateLimitFilter filter(int perMinute, int perHour, String trustedProxies) {
        return new MapRateLimitFilter(
                perMinute,
                perHour,
                new ClientIpResolver(trustedProxies),
                new ObjectMapper());
    }

    @Test
    void perMinuteLimitReturns429WithRetryAfter() throws Exception {
        MapRateLimitFilter filter = filter(2, 10, "");

        MockHttpServletResponse first = invoke(filter, "1.2.3.4", null);
        MockHttpServletResponse second = invoke(filter, "1.2.3.4", null);
        MockHttpServletResponse third = invoke(filter, "1.2.3.4", null);

        assertEquals(200, first.getStatus());
        assertEquals(200, second.getStatus());
        assertEquals(429, third.getStatus());
        assertNotNull(third.getHeader("Retry-After"));
    }

    @Test
    void separateClientsHaveIndependentWindows() throws Exception {
        MapRateLimitFilter filter = filter(1, 5, "");

        assertEquals(200, invoke(filter, "10.0.0.1", null).getStatus());
        assertEquals(429, invoke(filter, "10.0.0.1", null).getStatus());
        assertEquals(200, invoke(filter, "10.0.0.2", null).getStatus());
    }

    @Test
    void spoofedForwardedHeaderDoesNotBypassTheLimit() throws Exception {
        MapRateLimitFilter filter = filter(1, 5, "");

        assertEquals(200, invoke(filter, "203.0.113.9", "198.51.100.1").getStatus());
        assertEquals(429, invoke(filter, "203.0.113.9", "198.51.100.2").getStatus());
    }

    @Test
    void trustedProxyUsesTheForwardedClientAddress() throws Exception {
        MapRateLimitFilter filter = filter(1, 5, "10.0.0.0/8");

        assertEquals(200, invoke(filter, "10.0.0.5", "198.51.100.7").getStatus());
        assertEquals(200, invoke(filter, "10.0.0.5", "198.51.100.8").getStatus());
        assertEquals(429, invoke(filter, "10.0.0.5", "198.51.100.7").getStatus());
    }

    @Test
    void v2MapReadEndpointsAreLimitedAndUseSeparateClientWindows() throws Exception {
        MapRateLimitFilter filter = filter(1, 5, "");

        assertEquals(200, invokePath(filter, "1.2.3.4", "/api/v2/map/users").getStatus());
        assertEquals(429, invokePath(filter, "1.2.3.4", "/api/v2/map/filters").getStatus());
        assertEquals(200, invokePath(filter, "5.6.7.8", "/api/v2/map/users/abc").getStatus());
        assertEquals(429, invokePath(filter, "5.6.7.8", "/api/v2/map/users/abc").getStatus());
    }

    @Test
    void nonAggregateRequestsAreNotLimited() throws Exception {
        MapRateLimitFilter filter = filter(1, 5, "");

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/map/consent-links/confirm");
        request.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertNotNull(chain.getRequest());
    }

    private MockHttpServletResponse invoke(
            MapRateLimitFilter filter,
            String remoteAddr,
            String forwardedFor) throws Exception {
        return invokePath(filter, remoteAddr, "/api/v1/map/aggregates", forwardedFor);
    }

    private MockHttpServletResponse invokePath(
            MapRateLimitFilter filter,
            String remoteAddr,
            String path) throws Exception {
        return invokePath(filter, remoteAddr, path, null);
    }

    private MockHttpServletResponse invokePath(
            MapRateLimitFilter filter,
            String remoteAddr,
            String path,
            String forwardedFor) throws Exception {

        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setRemoteAddr(remoteAddr);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        if (response.getStatus() == 429) {
            assertNull(chain.getRequest());
        }
        return response;
    }
}
