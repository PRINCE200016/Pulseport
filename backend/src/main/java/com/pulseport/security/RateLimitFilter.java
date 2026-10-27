package com.pulseport.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Bucket4j throttling for unauthenticated auth endpoints (spec 8.3):
 * <ul>
 *   <li>login: 5 failed attempts / 15 min per account, plus a looser per-IP limit (successful
 *       logins are not counted);</li>
 *   <li>forgot-password (OTP request): 3 / hour per email;</li>
 *   <li>public registration (gym via platform QR, member via branch QR): 5 / hour per IP (D7);</li>
 *   <li>trial pass check-in: 30 / hour per IP (D76; a whole gym shares one Wi-Fi IP);</li>
 *   <li>online enquiry from the gym page: 5 / hour per IP (D79).</li>
 * </ul>
 * The per-account bucket is keyed on the identifier only, so rotating X-Forwarded-For values
 * cannot reset it. Per-IP buckets use {@link ClientIpResolver}, which ignores the client-supplied
 * part of X-Forwarded-For. The per-IP bucket is looser because a whole gym often shares one Wi-Fi IP.
 * Buckets are in-memory, which is correct for the single free-tier instance.
 */
@Component
@Slf4j
public class RateLimitFilter extends OncePerRequestFilter {

    static final int LOGIN_PER_ACCOUNT = 5;
    static final int LOGIN_PER_IP = 30;
    static final Duration LOGIN_WINDOW = Duration.ofMinutes(15);
    static final int OTP_PER_EMAIL = 3;
    static final Duration OTP_WINDOW = Duration.ofHours(1);
    static final int REGISTRATIONS_PER_IP = 5;
    static final Duration REGISTRATION_WINDOW = Duration.ofHours(1);
    static final int TRIAL_CHECK_INS_PER_IP = 30;
    static final int ENQUIRIES_PER_IP = 5;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final Cache<String, Bucket> loginAccountBuckets = newCache(LOGIN_WINDOW);
    private final Cache<String, Bucket> loginIpBuckets = newCache(LOGIN_WINDOW);
    private final Cache<String, Bucket> otpBuckets = newCache(OTP_WINDOW);
    private final Cache<String, Bucket> registrationBuckets = newCache(REGISTRATION_WINDOW);
    private final Cache<String, Bucket> trialCheckInBuckets = newCache(REGISTRATION_WINDOW);
    private final Cache<String, Bucket> enquiryBuckets = newCache(REGISTRATION_WINDOW);
    private final ClientIpResolver clientIpResolver;

    public RateLimitFilter(ClientIpResolver clientIpResolver) {
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = SecurityPaths.path(request);

        if (SecurityPaths.AUTH_LOGIN.equals(path)) {
            CachedBodyHttpServletRequest wrapped = new CachedBodyHttpServletRequest(request);
            String account = extractIdentifierFromJson(wrapped.getCachedBody()).toLowerCase();

            Bucket ipBucket = loginIpBuckets.get(clientIpResolver.resolve(request), k -> newBucket(LOGIN_PER_IP, LOGIN_WINDOW));
            Bucket accountBucket = loginAccountBuckets.get(account, k -> newBucket(LOGIN_PER_ACCOUNT, LOGIN_WINDOW));
            if (rejectIfExhausted(ipBucket, response) || rejectIfExhausted(accountBucket, response)) {
                return;
            }
            filterChain.doFilter(wrapped, response);
            // Only failed attempts count: a successful login gives its token back, so members signing in
            // on a gym's shared Wi-Fi, or a user who logs in several times, are never locked out.
            if (response.getStatus() < 400) {
                ipBucket.addTokens(1);
                accountBucket.addTokens(1);
            }
            return;
        }

        if (SecurityPaths.AUTH_FORGOT_PASSWORD.equals(path)) {
            CachedBodyHttpServletRequest wrapped = new CachedBodyHttpServletRequest(request);
            String email = extractIdentifierFromJson(wrapped.getCachedBody()).toLowerCase();

            Bucket bucket = otpBuckets.get(email, k -> newBucket(OTP_PER_EMAIL, OTP_WINDOW));
            if (rejectIfExhausted(bucket, response)) {
                return;
            }
            filterChain.doFilter(wrapped, response);
            return;
        }

        if (SecurityPaths.isPublicRegistration(path)) {
            Bucket bucket = registrationBuckets.get(clientIpResolver.resolve(request), k -> newBucket(REGISTRATIONS_PER_IP, REGISTRATION_WINDOW));
            if (rejectIfExhausted(bucket, response)) {
                return;
            }
        }

        if (SecurityPaths.isPublicTrialCheckIn(path)) {
            Bucket bucket = trialCheckInBuckets.get(clientIpResolver.resolve(request), k -> newBucket(TRIAL_CHECK_INS_PER_IP, REGISTRATION_WINDOW));
            if (rejectIfExhausted(bucket, response)) {
                return;
            }
        }

        if (SecurityPaths.isPublicEnquiry(path)) {
            Bucket bucket = enquiryBuckets.get(clientIpResolver.resolve(request), k -> newBucket(ENQUIRIES_PER_IP, REGISTRATION_WINDOW));
            if (rejectIfExhausted(bucket, response)) {
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    /** Clears all buckets. Used by tests that share one application context. */
    public void reset() {
        loginAccountBuckets.invalidateAll();
        loginIpBuckets.invalidateAll();
        otpBuckets.invalidateAll();
        registrationBuckets.invalidateAll();
        trialCheckInBuckets.invalidateAll();
        enquiryBuckets.invalidateAll();
    }

    private boolean rejectIfExhausted(Bucket bucket, HttpServletResponse response) throws IOException {
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            return false;
        }
        long waitSeconds = TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill());
        response.addHeader("Retry-After", String.valueOf(Math.max(1, waitSeconds)));
        SecurityResponseUtil.writeError(response, ErrorCode.RATE_LIMITED, ErrorCode.RATE_LIMITED.getDefaultMessage());
        return true;
    }

    private static Cache<String, Bucket> newCache(Duration window) {
        // Idle keys are evicted once their window has fully refilled.
        return Caffeine.newBuilder()
                .expireAfterAccess(window)
                .maximumSize(50_000)
                .build();
    }

    private static Bucket newBucket(int capacity, Duration window) {
        return Bucket.builder()
                .addLimit(Bandwidth.classic(capacity, Refill.intervally(capacity, window)))
                .build();
    }

    private String extractIdentifierFromJson(byte[] body) {
        if (body == null || body.length == 0) {
            return "unknown";
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(body);
            for (String field : new String[]{"identifier", "email", "phone"}) {
                if (root.hasNonNull(field) && !root.get(field).asText().isBlank()) {
                    return root.get(field).asText().trim();
                }
            }
        } catch (Exception ignored) {
            // Malformed JSON shares the "unknown" bucket; the controller will reject it anyway.
        }
        return "unknown";
    }
}
