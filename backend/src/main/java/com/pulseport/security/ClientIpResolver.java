package com.pulseport.security;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Finds the client IP for per-IP rate limits without trusting values the client can forge.
 *
 * <p>Each proxy appends the address it received the request from to X-Forwarded-For, so only the
 * entries added by our own proxies are trustworthy; the left part of the header is whatever the
 * client sent. With {@code trustedHops} proxies in front of the app (Render only: 1; Vercel then
 * Render: 2), the client is the entry {@code trustedHops} positions from the right. If the header
 * has fewer entries than that, the left-most entry is used, and without the header the socket
 * address is used (local development, tests).</p>
 *
 * <p>Set {@code TRUSTED_PROXY_HOPS} to the real number of proxies. Too high lets a client choose
 * its own IP; too low makes every user share the proxy's IP. To check, set
 * {@code LOGGING_LEVEL_COM_PULSEPORT_SECURITY_CLIENTIPRESOLVER=DEBUG} temporarily.</p>
 */
@Component
@Slf4j
public class ClientIpResolver {

    private final int trustedHops;

    public ClientIpResolver(@Value("${app.rate-limit.trusted-proxy-hops:1}") int trustedHops) {
        if (trustedHops < 1) {
            throw new IllegalArgumentException("app.rate-limit.trusted-proxy-hops must be at least 1");
        }
        this.trustedHops = trustedHops;
    }

    public String resolve(HttpServletRequest request) {
        String header = request.getHeader("X-Forwarded-For");
        if (header == null || header.isBlank()) {
            return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
        }
        String[] entries = header.split(",");
        int index = Math.max(0, entries.length - trustedHops);
        String ip = entries[index].trim();
        if (log.isDebugEnabled()) {
            log.debug("X-Forwarded-For has {} entries; trusted hops {}; client IP taken from entry {} = {}",
                    entries.length, trustedHops, index + 1, ip);
        }
        return ip.isEmpty() ? "unknown" : ip;
    }
}
