package com.remosens.geospatials.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientIpResolverTest {

    @Test
    void forwardedHeaderIsIgnoredWhenThePeerIsNotTrusted() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");
        MockHttpServletRequest request = request("203.0.113.9");
        request.addHeader("X-Forwarded-For", "198.51.100.7");
        request.addHeader("X-Forwarded-For", "198.51.100.8");

        assertEquals("203.0.113.9", resolver.resolve(request));
    }

    @Test
    void forwardedHeaderIsAcceptedFromATrustedProxy() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");
        MockHttpServletRequest request = request("10.0.0.5");
        request.addHeader("X-Forwarded-For", "198.51.100.7");

        assertEquals("198.51.100.7", resolver.resolve(request));
    }

    @Test
    void rightMostUntrustedHopWinsWhenAChainIsForwarded() {
        ClientIpResolver resolver = new ClientIpResolver(
                "10.0.0.0/8,192.168.0.0/16"
        );
        MockHttpServletRequest request = request("10.0.0.5");
        request.addHeader(
                "X-Forwarded-For",
                "198.51.100.9, 203.0.113.4, 10.0.0.7, 192.168.1.8"
        );

        assertEquals("203.0.113.4", resolver.resolve(request));
    }

    @Test
    void multipleForwardedForHeaderLinesAreCombinedInWireOrder() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");
        MockHttpServletRequest request = request("10.0.0.5");
        request.addHeader("X-Forwarded-For", "198.51.100.1, 10.0.0.7");
        request.addHeader("X-Forwarded-For", "198.51.100.2");

        assertEquals("198.51.100.2", resolver.resolve(request));

        MockHttpServletRequest second = request("10.0.0.5");
        second.addHeader("X-Forwarded-For", "198.51.100.1");
        second.addHeader("X-Forwarded-For", "10.0.0.8, 10.0.0.9");

        assertEquals("198.51.100.1", resolver.resolve(second));
    }

    @Test
    void allTrustedChainUsesTheLeftMostHop() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");
        MockHttpServletRequest request = request("10.0.0.5");
        request.addHeader("X-Forwarded-For", "10.0.0.1, 10.0.0.2, 10.0.0.3");

        assertEquals("10.0.0.1", resolver.resolve(request));
    }

    @Test
    void malformedForwardedIpsFallBackToTrustedPeerInsteadOfBeingUsed() {
        String[] malformed = {
                "999.1.1.1",
                "198.51.100.1/24",
                "198.51.100.1, not-an-ip",
                "198.51.100.1,",
                "  ,198.51.100.1",
                "198.51.100.01",
                "1.2.3",
                "[2001:db8::1]",
                "2001:db8::1%eth0",
                "2001:db8::1, garbage"
        };

        for (String header : malformed) {
            ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");
            MockHttpServletRequest request = request("10.0.0.5");
            request.addHeader("X-Forwarded-For", header);

            assertEquals(
                    "10.0.0.5",
                    resolver.resolve(request),
                    "Expected malformed header to fall back safely: " + header
            );
        }
    }

    @Test
    void trustedProxySupportsExactIpIpv4CidrAndIpv6Cidr() {
        ClientIpResolver exact = new ClientIpResolver("10.0.0.5,192.168.1.0/24");
        assertTrue(exact.isTrusted("10.0.0.5"));
        assertTrue(exact.isTrusted("192.168.1.200"));
        assertFalse(exact.isTrusted("192.168.2.1"));
        assertFalse(exact.isTrusted("10.0.0.6"));

        ClientIpResolver ipv6 = new ClientIpResolver("2001:db8::/32");
        assertTrue(ipv6.isTrusted("2001:db8::1"));
        assertTrue(ipv6.isTrusted("2001:0db8:0000:0000:0000:0000:0000:0001"));

        MockHttpServletRequest request = request("2001:db8::10");
        request.addHeader("X-Forwarded-For", "2001:0db8:0:0::99");
        assertEquals("2001:db8::99", ipv6.resolve(request));
    }

    @Test
    void missingOrBlankForwardedHeaderUsesRemoteAddress() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");

        MockHttpServletRequest noHeader = request("10.0.0.5");
        assertEquals("10.0.0.5", resolver.resolve(noHeader));

        MockHttpServletRequest blank = request("10.0.0.5");
        blank.addHeader("X-Forwarded-For", "   ");
        assertEquals("10.0.0.5", resolver.resolve(blank));
    }

    @Test
    void invalidTrustedProxyConfigurationFailsFast() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ClientIpResolver("proxy.internal")
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> new ClientIpResolver("10.0.0.0/33")
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> new ClientIpResolver("10.0.0.0/8,not-an-ip")
        );
    }

    private static MockHttpServletRequest request(String remoteAddress) {
        MockHttpServletRequest request =
                new MockHttpServletRequest("POST", "/api/v2/registrations");
        request.setRemoteAddr(remoteAddress);
        return request;
    }
}
