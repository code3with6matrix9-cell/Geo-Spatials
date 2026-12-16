package com.remosens.geospatials.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientIpResolverTest {

    @Test
    void forwardedHeaderIsIgnoredWhenThePeerIsNotTrusted() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");
        MockHttpServletRequest request = request("203.0.113.9", "198.51.100.7");

        assertEquals("203.0.113.9", resolver.resolve(request));
    }

    @Test
    void forwardedHeaderIsAcceptedFromATrustedProxy() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");
        MockHttpServletRequest request = request("10.0.0.5", "198.51.100.7");

        assertEquals("198.51.100.7", resolver.resolve(request));
    }

    @Test
    void rightMostUntrustedHopWinsWhenAChainIsSupplied() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8,192.168.0.1");
        MockHttpServletRequest request = request("10.0.0.5", "203.0.113.1, 198.51.100.7, 192.168.0.1");

        assertEquals("198.51.100.7", resolver.resolve(request));
    }

    @Test
    void emptyAllowlistNeverTrustsForwardedHeaders() {
        ClientIpResolver resolver = new ClientIpResolver("");
        MockHttpServletRequest request = request("10.0.0.5", "198.51.100.7");

        assertEquals("10.0.0.5", resolver.resolve(request));
    }

    @Test
    void exactIpAndIpv6CidrAreSupported() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.5,2001:db8::/32");

        assertTrue(resolver.isTrusted("10.0.0.5"));
        assertFalse(resolver.isTrusted("10.0.0.6"));
        assertTrue(resolver.isTrusted("2001:db8::1"));
        assertFalse(resolver.isTrusted("2001:db9::1"));
    }

    private MockHttpServletRequest request(String remoteAddr, String forwardedFor) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/map/aggregates");
        request.setRemoteAddr(remoteAddr);
        request.addHeader("X-Forwarded-For", forwardedFor);
        return request;
    }
}
