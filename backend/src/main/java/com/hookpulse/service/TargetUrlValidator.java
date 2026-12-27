package com.hookpulse.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

@Component
public class TargetUrlValidator {

    @FunctionalInterface
    interface DnsResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private final boolean allowPrivateTargets;
    private final DnsResolver dnsResolver;

    @Autowired
    public TargetUrlValidator(
            @Value("${hookpulse.security.allow-private-targets:false}") boolean allowPrivateTargets
    ) {
        this(allowPrivateTargets, InetAddress::getAllByName);
    }

    TargetUrlValidator(boolean allowPrivateTargets, DnsResolver dnsResolver) {
        this.allowPrivateTargets = allowPrivateTargets;
        this.dnsResolver = dnsResolver;
    }

    public void validate(String targetUrl) {
        if (targetUrl == null || targetUrl.isBlank()) {
            throw new IllegalArgumentException("Target URL must not be blank");
        }

        URI uri;
        try {
            uri = URI.create(targetUrl.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid target URL syntax: " + targetUrl);
        }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new IllegalArgumentException("Target URL scheme must be http or https");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("Target URL must include a valid host");
        }

        if (allowPrivateTargets) {
            return;
        }

        InetAddress[] addresses;
        try {
            addresses = dnsResolver.resolve(host);
        } catch (UnknownHostException ex) {
            throw new IllegalArgumentException("Could not resolve target host: " + host);
        }

        if (addresses.length == 0) {
            throw new IllegalArgumentException("Could not resolve target host: " + host);
        }

        for (InetAddress address : addresses) {
            if (isBlockedAddress(address)) {
                throw new IllegalArgumentException(
                        "Blocked by SSRF policy: target host resolves to a private or reserved address (" + host + ")"
                );
            }
        }
    }

    boolean isBlockedAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }

        byte[] raw = address.getAddress();
        if (address instanceof Inet4Address && raw.length == 4) {
            int first = raw[0] & 0xFF;
            int second = raw[1] & 0xFF;
            // CGNAT 100.64.0.0/10
            if (first == 100 && second >= 64 && second <= 127) {
                return true;
            }
            // "This network" 0.0.0.0/8
            if (first == 0) {
                return true;
            }
        }

        if (address instanceof Inet6Address && raw.length == 16) {
            int first = raw[0] & 0xFF;
            // Unique Local Address fc00::/7
            if ((first & 0xFE) == 0xFC) {
                return true;
            }
        }

        return false;
    }
}
