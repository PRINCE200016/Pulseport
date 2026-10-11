package com.pulseport.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class ApiRateLimitFilterTest {

    private final ApiRateLimitFilter filter = new ApiRateLimitFilter(new ClientIpResolver(1), 3, 2);
    private final AtomicInteger passed = new AtomicInteger();
    private final FilterChain chain = (req, res) -> passed.incrementAndGet();

    @AfterEach
    void clearContext() {
        TenantContext.clear();
    }

    private MockHttpServletResponse call(String path, String forwardedFor) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setRequestURI(path);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    @Test
    void limitsEachSignedInUserSeparately() throws Exception {
        TenantContext.set(1L, Role.MEMBER, 10L, 100L);
        for (int i = 0; i < 3; i++) {
            assertThat(call("/api/v1/auth/me", "203.0.113.5").getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse limited = call("/api/v1/auth/me", "203.0.113.5");
        assertThat(limited.getStatus()).isEqualTo(429);
        assertThat(Integer.parseInt(limited.getHeader("Retry-After"))).isPositive();

        // Another member on the same gym Wi-Fi IP has a budget of their own
        TenantContext.set(2L, Role.MEMBER, 10L, 100L);
        assertThat(call("/api/v1/auth/me", "203.0.113.5").getStatus()).isEqualTo(200);
        assertThat(passed).hasValue(4);
    }

    @Test
    void limitsAnonymousCallersPerClientIp() throws Exception {
        assertThat(call("/api/v1/public/subscription-plans", "203.0.113.7").getStatus()).isEqualTo(200);
        assertThat(call("/api/v1/public/subscription-plans", "203.0.113.7").getStatus()).isEqualTo(200);
        // A forged left-most entry does not give a fresh budget
        assertThat(call("/api/v1/public/subscription-plans", "6.6.6.6, 203.0.113.7").getStatus()).isEqualTo(429);

        assertThat(call("/api/v1/public/subscription-plans", "203.0.113.8").getStatus()).isEqualTo(200);
    }

    @Test
    void neverLimitsTheHealthPingOrNonApiPaths() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(call("/api/v1/health", "203.0.113.9").getStatus()).isEqualTo(200);
            assertThat(call("/swagger-ui.html", "203.0.113.9").getStatus()).isEqualTo(200);
        }
        assertThat(passed).hasValue(20);
    }

    @Test
    void resetClearsAllBudgets() throws Exception {
        for (int i = 0; i < 2; i++) {
            call("/api/v1/public/subscription-plans", "203.0.113.10");
        }
        assertThat(call("/api/v1/public/subscription-plans", "203.0.113.10").getStatus()).isEqualTo(429);

        filter.reset();

        assertThat(call("/api/v1/public/subscription-plans", "203.0.113.10").getStatus()).isEqualTo(200);
    }
}
