package com.nodev.notification.bl.sender;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Decides whether a TENANT-SUPPLIED host may be connected to from this service (SSRF protection).
 * Reusable by any gateway adapter that connects to a tenant-chosen host (SMTP now, HTTP later).
 * It knows nothing about protocols: each adapter keeps its own port policy.
 *
 * Applies ONLY to tenant-controlled outbound connections. The application's own infrastructure
 * (PostgreSQL, Redis, Kafka) is configured through application.properties and never goes through here.
 *
 * Two stages:
 *  - checkHost(): at save time, NO network call. Host name syntax, and literal IP addresses.
 *  - resolve(): at send time. Resolves the name and judges EVERY address it returns; one restricted
 *    address rejects the whole destination. The caller must then connect to one of the returned
 *    addresses, not to the name again: judging an address and later connecting to a re-resolved name is
 *    exactly the gap DNS rebinding uses.
 *
 * "Restricted" is decided from the raw address bytes against the IANA special-purpose ranges, not with
 * InetAddress.isSiteLocalAddress() and friends, which miss ranges (carrier-grade NAT, documentation,
 * benchmarking, reserved, NAT64 / 6to4 / Teredo embeddings...). IPv6 is an allowlist: only global
 * unicast (2000::/3) minus its special sub-ranges is public. IPv4-mapped and NAT64 addresses are judged
 * by the IPv4 address they carry.
 *
 * With allowPrivateHosts (a development switch) addresses and internal-looking names are accepted, but
 * syntax is still enforced.
 *
 * Syntax is checked here, not with Apache Commons Validator (DomainValidator, InetAddressValidator); it was
 * evaluated against the real classes and rejected. DomainValidator requires a TLD from its bundled list, which
 * rejects the reserved names this project's tests and local setups use (.test, .example, .internal, .local)
 * even in its "allow local" mode, accepts a trailing dot and normalises Unicode (full-width dots become '.'),
 * which are exactly what is refused here, and would need a dependency bump for every new TLD.
 * InetAddressValidator accepts IPv6 zone ids ("fe80::1%eth0") and CIDR suffixes ("::1/128"), so the character
 * pre-filter would stay, and it returns only a boolean, so the address would still be parsed here.
 * The one thing it caught, ambiguous IPv6 spellings, is closed by hasAmbiguousIpv6Spelling().
 *
 * Limits: answers differ in timing (an unresolvable name, a rejected address and a reachable one take
 * different time), so generic messages alone do not remove information leakage. Not a substitute for
 * network-level egress rules, which a production deployment should also have.
 * Immutable and thread-safe.
 */
public final class OutboundHostValidator {

    /** Name resolution, replaceable so tests never need live DNS. */
    @FunctionalInterface
    public interface HostResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    /** The outcome of resolve(). Carries no address on failure, so nothing about the network can leak. */
    public sealed interface Resolution {

        /** Every resolved address is acceptable. IPv4 first, then IPv6, no duplicates. */
        record Allowed(List<InetAddress> addresses) implements Resolution {
            public Allowed {
                addresses = List.copyOf(addresses);
            }
        }

        /** Bad syntax, an internal-looking name, or at least one restricted address. Never retried. */
        record Rejected() implements Resolution {
        }

        /** The name did not resolve. May be temporary. */
        record Unresolvable() implements Resolution {
        }
    }

    private static final int MAX_HOST_LENGTH = 253;
    private static final Pattern IPV4 = Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");
    private static final Pattern IPV6_CHARS = Pattern.compile("^[0-9A-Fa-f:.]{2,45}$");
    private static final Pattern HOST_CHARS = Pattern.compile("^[0-9A-Za-z.:-]+$");
    private static final Pattern LABEL = Pattern.compile("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$");

    // Names that exist only inside a network. Checked on a lower-cased name.
    private static final List<String> INTERNAL_SUFFIXES =
            List.of("localhost", "local", "internal", "localdomain", "home.arpa", "in-addr.arpa", "ip6.arpa");

    // IANA IPv4 special-purpose ranges that are not public: {network, prefix length}.
    private static final int[][] RESTRICTED_V4 = {
            cidr(0, 0, 0, 0, 8),          // "this network"
            cidr(10, 0, 0, 0, 8),         // private
            cidr(100, 64, 0, 0, 10),      // carrier-grade NAT
            cidr(127, 0, 0, 0, 8),        // loopback
            cidr(169, 254, 0, 0, 16),     // link-local (cloud metadata lives here)
            cidr(172, 16, 0, 0, 12),      // private
            cidr(192, 0, 0, 0, 24),       // IETF protocol assignments
            cidr(192, 0, 2, 0, 24),       // documentation
            cidr(192, 88, 99, 0, 24),     // deprecated 6to4 relay
            cidr(192, 168, 0, 0, 16),     // private
            cidr(198, 18, 0, 0, 15),      // benchmarking
            cidr(198, 51, 100, 0, 24),    // documentation
            cidr(203, 0, 113, 0, 24),     // documentation
            cidr(224, 0, 0, 0, 4),        // multicast
            cidr(240, 0, 0, 0, 4)         // reserved, incl. the broadcast address
    };

    private final boolean allowPrivateHosts;
    private final HostResolver resolver;

    public OutboundHostValidator(boolean allowPrivateHosts) {
        this(allowPrivateHosts, InetAddress::getAllByName);
    }

    public OutboundHostValidator(boolean allowPrivateHosts, HostResolver resolver) {
        this.allowPrivateHosts = allowPrivateHosts;
        this.resolver = resolver;
    }

    /** True when the development switch is on, so private and internal destinations are accepted. */
    public boolean allowsPrivateHosts() {
        return allowPrivateHosts;
    }

    /**
     * Save-time check, no network call. Returns zero or one problem sentence that names the field
     * and never includes the value.
     */
    public List<String> checkHost(String field, String host) {
        Parsed parsed = parse(host);
        String reason = switch (parsed.kind()) {
            case BLANK -> "must not be blank";
            case INVALID -> "must be a valid host name or IP address";
            case LITERAL -> !allowPrivateHosts && !isPubliclyRoutable(parsed.literal())
                    ? "must be a publicly reachable host" : null;
            case NAME -> !allowPrivateHosts && isInternalName(parsed.name())
                    ? "must be a publicly reachable host" : null;
        };
        return reason == null ? List.of() : List.of(field + " " + reason);
    }

    /** Send-time check: resolves the host and judges every address it returns. */
    public Resolution resolve(String host) {
        Parsed parsed = parse(host);
        switch (parsed.kind()) {
            case BLANK, INVALID -> {
                return new Resolution.Rejected();
            }
            case NAME -> {
                if (!allowPrivateHosts && isInternalName(parsed.name())) {
                    return new Resolution.Rejected();
                }
            }
            case LITERAL -> {
            }
        }

        InetAddress[] found;
        if (parsed.kind() == Kind.LITERAL) {
            found = new InetAddress[]{parsed.literal()};
        } else {
            try {
                found = resolver.resolve(parsed.name());
            } catch (UnknownHostException e) {
                return new Resolution.Unresolvable();
            }
        }
        if (found == null || found.length == 0) {
            return new Resolution.Unresolvable();
        }

        Set<InetAddress> ipv4 = new LinkedHashSet<>();
        Set<InetAddress> ipv6 = new LinkedHashSet<>();
        for (InetAddress address : found) {
            if (!allowPrivateHosts && !isPubliclyRoutable(address)) {
                return new Resolution.Rejected();      // ONE restricted address rejects the destination
            }
            (address.getAddress().length == 4 ? ipv4 : ipv6).add(address);
        }
        List<InetAddress> ordered = new ArrayList<>(ipv4);
        ordered.addAll(ipv6);
        return new Resolution.Allowed(ordered);
    }

    /** True if the address is on the public internet, judged from its raw bytes. */
    public static boolean isPubliclyRoutable(InetAddress address) {
        return isPubliclyRoutable(address.getAddress());
    }

    // Package-private so tests can also feed raw 16-byte IPv4-mapped addresses, which InetAddress
    // itself normalises to IPv4.
    static boolean isPubliclyRoutable(byte[] raw) {
        if (raw.length == 4) {
            return !restrictedV4(raw, 0);
        }
        if (raw.length == 16) {
            return publicV6(raw);
        }
        return false;
    }

    private static boolean publicV6(byte[] b) {
        // IPv4-mapped ::ffff:a.b.c.d is judged as the IPv4 address it carries.
        if (zeros(b, 0, 10) && (b[10] & 0xff) == 0xff && (b[11] & 0xff) == 0xff) {
            return !restrictedV4(b, 12);
        }
        // ::/96: unspecified, loopback, and the deprecated IPv4-compatible form.
        if (zeros(b, 0, 12)) {
            return false;
        }
        // NAT64 64:ff9b::/96 is judged as the IPv4 address it carries.
        if ((b[0] & 0xff) == 0x00 && (b[1] & 0xff) == 0x64 && (b[2] & 0xff) == 0xff
                && (b[3] & 0xff) == 0x9b && zeros(b, 4, 8)) {
            return !restrictedV4(b, 12);
        }
        // Allowlist: only global unicast 2000::/3 can be public. Everything else (unique-local fc00::/7,
        // link-local fe80::/10, site-local, multicast ff00::/8, 64:ff9b:1::/48, 100::/64, 5f00::/16...) is not.
        if ((b[0] & 0xE0) != 0x20) {
            return false;
        }
        int b0 = b[0] & 0xff, b1 = b[1] & 0xff, b2 = b[2] & 0xff, b3 = b[3] & 0xff;
        if (b0 == 0x20 && b1 == 0x01 && (b2 & 0xFE) == 0x00) {
            return false;                                   // 2001::/23 protocol assignments, incl. Teredo
        }
        if (b0 == 0x20 && b1 == 0x01 && b2 == 0x0d && b3 == 0xb8) {
            return false;                                   // 2001:db8::/32 documentation
        }
        if (b0 == 0x20 && b1 == 0x02) {
            return false;                                   // 2002::/16 6to4, embeds an IPv4 address
        }
        if (b0 == 0x3f && b1 == 0xff && (b2 & 0xF0) == 0x00) {
            return false;                                   // 3fff::/20 documentation
        }
        return true;
    }

    private static boolean restrictedV4(byte[] b, int offset) {
        int ip = ((b[offset] & 0xff) << 24) | ((b[offset + 1] & 0xff) << 16)
                | ((b[offset + 2] & 0xff) << 8) | (b[offset + 3] & 0xff);
        for (int[] range : RESTRICTED_V4) {
            int mask = range[1] == 0 ? 0 : -1 << (32 - range[1]);
            if ((ip & mask) == (range[0] & mask)) {
                return true;
            }
        }
        return false;
    }

    private static boolean zeros(byte[] b, int from, int count) {
        for (int i = from; i < from + count; i++) {
            if (b[i] != 0) {
                return false;
            }
        }
        return true;
    }

    private static int[] cidr(int a, int b, int c, int d, int bits) {
        return new int[]{(a << 24) | (b << 16) | (c << 8) | d, bits};
    }

    private static boolean isInternalName(String name) {
        if (name.indexOf('.') < 0) {
            return true;                                    // a single-label name is an internal name
        }
        for (String suffix : INTERNAL_SUFFIXES) {
            if (name.equals(suffix) || name.endsWith("." + suffix)) {
                return true;
            }
        }
        return false;
    }

    private enum Kind {BLANK, INVALID, LITERAL, NAME}

    private record Parsed(Kind kind, InetAddress literal, String name) {
    }

    // No network call, ever: a literal is parsed here, and a name is only checked for shape.
    private static Parsed parse(String host) {
        if (host == null || host.isBlank()) {
            return new Parsed(Kind.BLANK, null, null);
        }
        if (host.length() > MAX_HOST_LENGTH || !HOST_CHARS.matcher(host).matches()) {
            return invalid();                               // whitespace, brackets, zone ids, non-ASCII, '_' ...
        }

        if (host.indexOf(':') >= 0) {
            if (!IPV6_CHARS.matcher(host).matches() || hasAmbiguousIpv6Spelling(host)) {
                return invalid();
            }
            try {
                // A string containing ':' is only ever parsed as an IPv6 literal (or rejected), never looked up.
                return new Parsed(Kind.LITERAL, InetAddress.getByName(host), null);
            } catch (UnknownHostException e) {
                return invalid();
            }
        }

        if (IPV4.matcher(host).matches()) {
            byte[] raw = strictOctets(host);
            if (raw == null) {
                return invalid();
            }
            try {
                return new Parsed(Kind.LITERAL, InetAddress.getByAddress(raw), null);
            } catch (UnknownHostException e) {
                return invalid();
            }
        }

        String name = host.toLowerCase(java.util.Locale.ROOT);
        String[] labels = name.split("\\.", -1);                // -1 keeps empty labels, so "a..b" and "a." are rejected
        for (String label : labels) {
            if (!LABEL.matcher(label).matches()) {
                return invalid();
            }
        }
        // A real top-level domain starts with a letter. This rejects number-like names such as 2130706433,
        // 127.1 or 0x7f.1, which some resolvers turn into an IP address.
        if (!Character.isLetter(labels[labels.length - 1].charAt(0))) {
            return invalid();
        }
        return new Parsed(Kind.NAME, null, name);
    }

    private static Parsed invalid() {
        return new Parsed(Kind.INVALID, null, null);
    }

    // Dotted-quad bytes, or null if it is not one: an octet above 255, or leading zeros, which some
    // stacks read as octal ("010.0.0.1" is 8.0.0.1 there and 10.0.0.1 elsewhere).
    private static byte[] strictOctets(String text) {
        var matcher = IPV4.matcher(text);
        if (!matcher.matches()) {
            return null;
        }
        byte[] raw = new byte[4];
        for (int i = 0; i < 4; i++) {
            String part = matcher.group(i + 1);
            int value = Integer.parseInt(part);
            if (value > 255 || (part.length() > 1 && part.startsWith("0"))) {
                return null;
            }
            raw[i] = (byte) value;
        }
        return raw;
    }

    // The JDK accepts two IPv6 spellings that other parsers read differently or reject: an IPv4 tail with
    // leading zeros ("::ffff:0177.0.0.1" is 177.0.0.1 to the JDK, 127.0.0.1 to an octal reader) and a hex
    // group of more than four digits ("::05AE6:eB"). Plain IPv4 already refuses leading zeros; this is the
    // same rule inside IPv6. Everything else about the structure is left to the JDK parser.
    private static boolean hasAmbiguousIpv6Spelling(String host) {
        String[] groups = host.split(":", -1);
        for (int i = 0; i < groups.length; i++) {
            if (groups[i].indexOf('.') >= 0) {
                if (i != groups.length - 1 || strictOctets(groups[i]) == null) {
                    return true;                            // a dotted part belongs only at the end, and must be strict
                }
            } else if (groups[i].length() > 4) {
                return true;
            }
        }
        return false;
    }
}
