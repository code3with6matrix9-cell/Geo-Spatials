package com.remosens.geospatials.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

/**
 * Resolves the effective client address for rate limiting without trusting arbitrary
 * client-supplied forwarding headers.
 *
 * <p>{@code X-Forwarded-For} is only considered when the immediate peer
 * ({@code request.getRemoteAddr()}) is in the configured trusted-proxy allowlist.
 * Multiple {@code X-Forwarded-For} header lines are combined in wire order, and the
 * right-most untrusted address is used so a client cannot smuggle a fake address in
 * front of the real peer chain. Any malformed forwarded address causes the forwarding
 * header to be rejected and the trusted peer address to be used instead.</p>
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

        List<String> hops = readForwardedHops(request);
        if (hops == null || hops.isEmpty()) {
            return remoteAddress;
        }

        List<ParsedIp> parsedHops = new ArrayList<>(hops.size());
        for (String hop : hops) {
            ParsedIp parsed = ParsedIp.parse(hop);
            if (parsed == null) {
                // Reject malformed forwarded values safely: never trust a partial
                // or unparsable chain. Falling back to the trusted peer keeps the
                // limiter fail-closed instead of letting malformed text bypass it.
                return remoteAddress;
            }
            parsedHops.add(parsed);
        }

        for (int index = parsedHops.size() - 1; index >= 0; index--) {
            ParsedIp candidate = parsedHops.get(index);
            if (!isTrusted(candidate)) {
                return candidate.canonicalAddress();
            }
        }

        // Every hop is a trusted proxy. The left-most entry is the original caller.
        return parsedHops.get(0).canonicalAddress();
    }

    public boolean isTrusted(String address) {
        ParsedIp candidate = ParsedIp.parse(address);
        return candidate != null && isTrusted(candidate);
    }

    private boolean isTrusted(ParsedIp candidate) {
        for (CidrBlock trusted : trustedProxies) {
            if (trusted.contains(candidate)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return the ordered comma-separated hops from all X-Forwarded-For header
     * lines, or {@code null} when a line contains an empty/malformed element.
     */
    private static List<String> readForwardedHops(
            jakarta.servlet.http.HttpServletRequest request
    ) {
        Enumeration<String> headers = request.getHeaders("X-Forwarded-For");
        if (headers == null) {
            return List.of();
        }

        List<String> hops = new ArrayList<>();
        boolean sawHeader = false;
        while (headers.hasMoreElements()) {
            String header = headers.nextElement();
            if (header == null) {
                continue;
            }
            sawHeader = true;
            String[] elements = header.split(",", -1);
            for (String element : elements) {
                String candidate = element.trim();
                if (candidate.isEmpty()) {
                    return null;
                }
                hops.add(candidate);
            }
        }
        if (!sawHeader) {
            return List.of();
        }
        return hops;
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
            CidrBlock block = CidrBlock.parseEntry(value);
            if (block == null) {
                throw new IllegalArgumentException(
                        "Invalid trusted proxy entry; use an IP literal or CIDR block: " + value);
            }
            parsed.add(block);
        }
        return List.copyOf(parsed);
    }

    private record ParsedIp(byte[] bytes, String canonicalAddress) {

        static ParsedIp parse(String value) {
            if (value == null || value.isBlank()) {
                return null;
            }
            String host = value.trim();
            if (!isValidIpLiteral(host)) {
                return null;
            }
            try {
                InetAddress address = InetAddress.getByName(host);
                byte[] bytes = address.getAddress().clone();
                return new ParsedIp(bytes, canonicalize(bytes));
            } catch (UnknownHostException exception) {
                return null;
            }
        }

        private static String canonicalize(byte[] bytes) {
            if (bytes.length == 4) {
                return (bytes[0] & 0xFF)
                        + "." + (bytes[1] & 0xFF)
                        + "." + (bytes[2] & 0xFF)
                        + "." + (bytes[3] & 0xFF);
            }
            int[] groups = new int[8];
            for (int index = 0; index < groups.length; index++) {
                groups[index] = ((bytes[index * 2] & 0xFF) << 8)
                        | (bytes[index * 2 + 1] & 0xFF);
            }
            int bestStart = -1;
            int bestLength = 0;
            for (int index = 0; index < groups.length; ) {
                if (groups[index] != 0) {
                    index++;
                    continue;
                }
                int runStart = index;
                while (index < groups.length && groups[index] == 0) {
                    index++;
                }
                int runLength = index - runStart;
                if (runLength >= 2 && runLength > bestLength) {
                    bestStart = runStart;
                    bestLength = runLength;
                }
            }
            StringBuilder canonical = new StringBuilder();
            for (int index = 0; index < groups.length; ) {
                if (index == bestStart) {
                    canonical.append("::");
                    index += bestLength;
                    continue;
                }
                if (!canonical.isEmpty()
                        && canonical.charAt(canonical.length() - 1) != ':') {
                    canonical.append(':');
                }
                canonical.append(Integer.toHexString(groups[index]));
                index++;
            }
            return canonical.toString();
        }

        private static boolean isValidIpLiteral(String value) {
            if (value == null
                    || value.isEmpty()
                    || value.contains("/")
                    || value.contains("%")
                    || value.startsWith("[")
                    || value.endsWith("]")) {
                return false;
            }
            if (value.indexOf(':') < 0) {
                return isValidIpv4(value);
            }
            long colonCount = value.chars().filter(character -> character == ':').count();
            return colonCount >= 2
                    && value.matches("[0-9A-Fa-f:.]+");
        }

        private static boolean isValidIpv4(String value) {
            String[] parts = value.split("\\.", -1);
            if (parts.length != 4) {
                return false;
            }
            for (String part : parts) {
                if (part.isEmpty() || part.length() > 3) {
                    return false;
                }
                if (part.length() > 1 && part.charAt(0) == '0') {
                    return false;
                }
                for (int index = 0; index < part.length(); index++) {
                    char character = part.charAt(index);
                    if (character < '0' || character > '9') {
                        return false;
                    }
                }
                if (Integer.parseInt(part) > 255) {
                    return false;
                }
            }
            return true;
        }
    }

    private record CidrBlock(byte[] network, int prefixLength) {

        static CidrBlock parseEntry(String value) {
            if (value == null || value.isBlank()) {
                return null;
            }
            String addressText = value.trim();
            int slash = addressText.indexOf('/');
            String host = slash >= 0 ? addressText.substring(0, slash) : addressText;
            ParsedIp parsed = ParsedIp.parse(host);
            if (parsed == null) {
                return null;
            }
            if (slash >= 0 && addressText.indexOf('/', slash + 1) >= 0) {
                return null;
            }

            byte[] bytes = parsed.bytes();
            int maxPrefix = bytes.length * 8;
            int prefix = maxPrefix;
            if (slash >= 0) {
                String prefixText = addressText.substring(slash + 1);
                if (prefixText.isEmpty() || !prefixText.chars().allMatch(
                        character -> character >= '0' && character <= '9')) {
                    return null;
                }
                try {
                    prefix = Integer.parseInt(prefixText);
                } catch (NumberFormatException exception) {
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

        boolean contains(ParsedIp candidate) {
            if (candidate.bytes().length != network.length) {
                return false;
            }
            for (int index = 0; index < network.length; index++) {
                int mask = maskFor(index, prefixLength);
                if ((candidate.bytes()[index] & mask) != (network[index] & mask)) {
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
    }
}
