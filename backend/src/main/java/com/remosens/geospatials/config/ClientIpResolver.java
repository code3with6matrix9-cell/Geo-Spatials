package com.remosens.geospatials.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

/**
 * Resolves the effective client address for rate limiting without trusting arbitrary
 * client-supplied forwarding headers.
 *
 * <p>{@code X-Forwarded-For} is only considered when the immediate peer
 * ({@code request.getRemoteAddr()}) is in the configured trusted-proxy allowlist.
 * The allowlist accepts exact IP literals and IPv4/IPv6 CIDR blocks. When the header
 * is accepted, the right-most untrusted address is used so a client cannot smuggle a
 * fake address in front of the real peer chain.</p>
 *
 * <p>Default allowlist is empty, which means forwarding headers are ignored entirely.
 * Configure this only with the exact addresses/CIDRs of your reverse proxy or load
 * balancer.</p>
 */
@Component
public class ClientIpResolver {

    private final List<CidrBlock> trustedProxies;

    public ClientIpResolver(@Value("${app.map.rate-limit.trusted-proxies:}") String trustedProxies) {
        this.trustedProxies = parseTrustedProxies(trustedProxies);
    }

    public String resolve(jakarta.servlet.http.HttpServletRequest request) {
        String remoteAddress = request.getRemoteAddr();
        if (!isTrusted(remoteAddress)) {
            return remoteAddress;
        }

        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded == null || forwarded.isBlank()) {
            return remoteAddress;
        }

        String[] hops = forwarded.split(",");
        for (int index = hops.length - 1; index >= 0; index--) {
            String candidate = hops[index].trim();
            if (candidate.isEmpty()) {
                continue;
            }
            if (!isTrusted(candidate)) {
                return candidate;
            }
        }

        // Every hop is a trusted proxy. The left-most entry is the original caller.
        return hops.length > 0 ? hops[0].trim() : remoteAddress;
    }

    public boolean isTrusted(String address) {
        if (address == null || address.isBlank()) {
            return false;
        }
        CidrBlock candidate = CidrBlock.parse(address);
        if (candidate == null) {
            return false;
        }
        for (CidrBlock trusted : trustedProxies) {
            if (trusted.contains(candidate)) {
                return true;
            }
        }
        return false;
    }

    private static List<CidrBlock> parseTrustedProxies(String raw) {
        List<CidrBlock> parsed = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return List.copyOf(parsed);
        }
        for (String entry : raw.split(",")) {
            String value = entry.trim();
            if (value.isEmpty()) {
                continue;
            }
            CidrBlock block = CidrBlock.parse(value);
            if (block == null) {
                throw new IllegalArgumentException(
                        "Invalid trusted proxy entry; use an IP literal or CIDR block: " + value);
            }
            parsed.add(block);
        }
        return List.copyOf(parsed);
    }

    private record CidrBlock(byte[] network, int prefixLength) {

        static CidrBlock parse(String value) {
            if (value == null || value.isBlank()) {
                return null;
            }
            String addressText = value.trim();
            int slash = addressText.indexOf('/');
            String host = slash >= 0 ? addressText.substring(0, slash) : addressText;
            if (host.isBlank()) {
                return null;
            }

            InetAddress address;
            try {
                if (!isIpLiteral(host)) {
                    return null;
                }
                address = InetAddress.getByName(host);
            } catch (UnknownHostException ex) {
                return null;
            }

            byte[] bytes = address.getAddress();
            int maxPrefix = bytes.length * 8;
            int prefix = maxPrefix;
            if (slash >= 0) {
                try {
                    prefix = Integer.parseInt(addressText.substring(slash + 1));
                } catch (NumberFormatException ex) {
                    return null;
                }
                if (prefix < 0 || prefix > maxPrefix) {
                    return null;
                }
            }

            byte[] network = bytes.clone();
            applyMask(network, prefix);
            return new CidrBlock(network, prefix);
        }

        boolean contains(CidrBlock candidate) {
            if (candidate.network.length != network.length) {
                return false;
            }
            if (candidate.prefixLength < prefixLength) {
                return false;
            }
            for (int index = 0; index < network.length; index++) {
                int mask = maskFor(index, prefixLength);
                if ((candidate.network[index] & mask) != (network[index] & mask)) {
                    return false;
                }
            }
            return true;
        }

        private static void applyMask(byte[] address, int prefix) {
            for (int index = 0; index < address.length; index++) {
                address[index] = (byte) (address[index] & maskFor(index, prefix));
            }
        }

        private static int maskFor(int byteIndex, int prefix) {
            int bitsBeforeByte = byteIndex * 8;
            if (prefix >= bitsBeforeByte + 8) {
                return 0xFF;
            }
            if (prefix <= bitsBeforeByte) {
                return 0;
            }
            return 0xFF << (8 - (prefix - bitsBeforeByte));
        }

        private static boolean isIpLiteral(String value) {
            return value.matches("[0-9.]+") || value.contains(":");
        }
    }
}
