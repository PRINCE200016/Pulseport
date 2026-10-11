package com.pulseport.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.pulseport.common.ErrorCode;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.Refill;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * General request budget for every /api/v1 endpoint (D24), on top of the stricter login, OTP and
 * registration limits in {@link RateLimitFilter}. Runs after {@link JwtAuthFilter}:
 * <ul>
 *   <li>signed-in callers are limited per user, so members sharing a gym's Wi-Fi IP do not
 *       share a budget;</li>
 *   <li>anonymous callers are limited per client IP ({@link ClientIpResolver}).</li>
 * </ul>
 * The keep-alive ping GET /api/v1/health is exempt. Rejections are RATE_LIMITED (429) with
 * Retry-After. Buckets are in memory, which is correct for the single instance (D25).
 */
@Component
public class ApiRateLimitFilter extends OncePerRequestFilter {

    private static final Duration WINDOW = Duration.ofMinutes(1);
    static final String HEALTH = "/api/v1/health";

    private final ClientIpResolver clientIpResolver;
    private final int perUserPerMinute;
    private final int perIpPerMinute;
    // Idle keys are evicted once their one-minute window has refilled; the size cap bounds memory
    // even if an attacker rotates IPs.
    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(2))
            .maximumSize(50_000)
            .build();

    public ApiRateLimitFilter(ClientIpResolver clientIpResolver,
                              @Value("${app.rate-limit.api.per-user-per-minute:120}") int perUserPerMinute,
                              @Value("${app.rate-limit.api.per-ip-per-minute:60}") int perIpPerMinute) {
        this.clientIpResolver = clientIpResolver;
        this.perUserPerMinute = perUserPerMinute;
        this.perIpPerMinute = perIpPerMinute;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = SecurityPaths.path(request);
        return !path.startsWith("/api/v1/") || path.equals(HEALTH);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Long userId = TenantContext.getUserId();
        Bucket bucket = userId != null
                ? buckets.get("user:" + userId, k -> newBucket(perUserPerMinute))
                : buckets.get("ip:" + clientIpResolver.resolve(request), k -> newBucket(perIpPerMinute));

        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (!probe.isConsumed()) {
            long waitSeconds = TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill());
            response.addHeader("Retry-After", String.valueOf(Math.max(1, waitSeconds)));
            SecurityResponseUtil.writeError(response, ErrorCode.RATE_LIMITED, ErrorCode.RATE_LIMITED.getDefaultMessage());
            return;
        }
        filterChain.doFilter(request, response);
    }

    /** Clears all buckets. Used by tests that share one application context. */
    public void reset() {
        buckets.invalidateAll();
    }

    private static Bucket newBucket(int perMinute) {
        // Greedy refill: tokens come back gradually, so a client that pauses briefly can continue.
        return Bucket.builder()
                .addLimit(Bandwidth.classic(perMinute, Refill.greedy(perMinute, WINDOW)))
                .build();
    }
}
