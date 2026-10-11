package com.pulseport.security;

import com.pulseport.auth.User;
import com.pulseport.common.RequestIdFilter;
import com.pulseport.gym.Branch;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.support.IntegrationTestSupport;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.security.web.SecurityFilterChain;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The real security filter chain against PostgreSQL. */
class SecurityFilterChainIntegrationTest extends IntegrationTestSupport {

    private static final String PROBE = "/api/v1/test/tenant-probe/users";

    @Autowired private SecurityFilterChain securityFilterChain;
    @Autowired private ApplicationContext applicationContext;
    @Autowired private JwtProperties jwtProperties;

    // ── Order and registration ────────────────────────────────────────────────────

    @Test
    @DisplayName("custom filters run in the documented order inside the security chain")
    void filterOrder() {
        List<Class<?>> chain = securityFilterChain.getFilters().stream().<Class<?>>map(Object::getClass).toList();
        List<Class<? extends Filter>> expected = List.of(
                RequestIdFilter.class, OverloadProtectionFilter.class, RateLimitFilter.class, JwtAuthFilter.class,
                ApiRateLimitFilter.class, MustChangePasswordFilter.class, TenantFilterEnabler.class,
                SubscriptionGuardFilter.class);

        List<Integer> positions = expected.stream().map(chain::indexOf).toList();
        assertThat(positions).doesNotContain(-1);
        assertThat(positions).isSorted();
        assertThat(positions.get(7) - positions.get(0)).isEqualTo(7); // contiguous
    }

    @Test
    @DisplayName("custom filters are not also registered as plain servlet filters")
    void noDuplicateServletRegistration() {
        var registrations = applicationContext.getBeansOfType(FilterRegistrationBean.class).values().stream()
                .filter(r -> r.getFilter() instanceof RequestIdFilter || r.getFilter() instanceof RateLimitFilter
                        || r.getFilter() instanceof JwtAuthFilter || r.getFilter() instanceof MustChangePasswordFilter
                        || r.getFilter() instanceof TenantFilterEnabler || r.getFilter() instanceof SubscriptionGuardFilter
                        || r.getFilter() instanceof OverloadProtectionFilter || r.getFilter() instanceof ApiRateLimitFilter)
                .toList();
        assertThat(registrations).hasSize(8).allMatch(r -> !r.isEnabled());
    }

    // ── JSON envelope on every rejection ──────────────────────────────────────────

    @Test
    @DisplayName("missing or non-Bearer Authorization on a protected endpoint -> 401 TOKEN_INVALID JSON envelope (D8)")
    void missingToken() throws Exception {
        mockMvc.perform(get(PROBE))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"))
                .andExpect(jsonPath("$.requestId").exists());

        mockMvc.perform(get(PROBE).header("Authorization", "Basic dXNlcjpwYXNz"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"));
    }

    @Test
    @DisplayName("method-secured auth endpoints without a token -> 401 TOKEN_INVALID, not 403 (D8 regression)")
    void methodSecuredEndpointWithoutToken() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"));

        mockMvc.perform(post("/api/v1/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Old-Pass-123\",\"newPassword\":\"New-Pass-456\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"));
    }

    @Test
    @DisplayName("garbage token -> 401 TOKEN_INVALID; expired token -> 401 TOKEN_EXPIRED")
    void badTokens() throws Exception {
        mockMvc.perform(get(PROBE).header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"));

        JwtService pastIssuer = new JwtService(jwtProperties,
                Clock.fixed(Instant.now().minusSeconds(24 * 3600), ZoneOffset.UTC));
        pastIssuer.init();
        String expired = pastIssuer.createAccessToken(1L, Role.PLATFORM_ADMIN, null, null, false);

        mockMvc.perform(get(PROBE).header("Authorization", bearer(expired)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_EXPIRED"));
    }

    @Test
    @DisplayName("unknown endpoint for an authenticated user -> 404 JSON envelope, not an HTML error page")
    void unknownEndpointIsJson() throws Exception {
        Gym gym = createGym(GymStatus.ACTIVE);
        Branch branch = createBranch(gym);
        String memberToken = accessTokenFor(createUser(Role.MEMBER, gym.getId(), branch.getId(), "ACTIVE", null));

        mockMvc.perform(get("/api/v1/does-not-exist").header("Authorization", bearer(memberToken)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
    }

    // ── Rate limiting ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("6th login for one account in 15 min -> 429; rotating X-Forwarded-For does not reset it")
    void loginRateLimitPerAccount() throws Exception {
        String account = unique("victim") + "@example.com";
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .header("X-Forwarded-For", "10.0.0." + i)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"identifier\":\"%s\",\"password\":\"guess-%d\"}".formatted(account, i)))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", "10.0.0.99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"%s\",\"password\":\"guess\"}".formatted(account)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"));

        // A different account is unaffected.
        login(unique("other") + "@example.com", "x").andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("31st login from one IP in 15 min -> 429 even when every attempt uses a different account (D7)")
    void loginRateLimitPerIp() throws Exception {
        String ip = "203.0.113." + (System.nanoTime() % 200);
        for (int i = 0; i < 30; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .header("X-Forwarded-For", ip)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"identifier\":\"%s\",\"password\":\"x\"}".formatted(unique("spray") + "@example.com")))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"%s\",\"password\":\"x\"}".formatted(unique("spray") + "@example.com")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"));
    }

    @Test
    @DisplayName("4th forgot-password for one email in an hour -> 429 RATE_LIMITED")
    void otpRateLimit() throws Exception {
        String body = "{\"email\":\"%s\"}".formatted(unique("otp") + "@example.com");
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"));
    }

    // ── Tenant isolation (Hibernate filters, no hand-written conditions) ──────────

    @Test
    @DisplayName("owner sees own gym only; branch admin own branch only; member own gym; platform admin all")
    void tenantFiltersScopeQueries() throws Exception {
        Gym gymA = createGym(GymStatus.ACTIVE);
        Branch a1 = createBranch(gymA);
        Branch a2 = createBranch(gymA);
        Gym gymB = createGym(GymStatus.ACTIVE);
        Branch b1 = createBranch(gymB);

        User ownerA = createUser(Role.GYM_OWNER, gymA.getId(), null, "ACTIVE", null);
        User adminA1 = createUser(Role.BRANCH_ADMIN, gymA.getId(), a1.getId(), "ACTIVE", null);
        User memberA1 = createUser(Role.MEMBER, gymA.getId(), a1.getId(), "ACTIVE", null);
        User memberA2 = createUser(Role.MEMBER, gymA.getId(), a2.getId(), "ACTIVE", null);
        User memberB1 = createUser(Role.MEMBER, gymB.getId(), b1.getId(), "ACTIVE", null);
        User platformAdmin = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);

        int a1Id = adminA1.getId().intValue(), m1 = memberA1.getId().intValue(), m2 = memberA2.getId().intValue();
        int oA = ownerA.getId().intValue(), mB = memberB1.getId().intValue();

        mockMvc.perform(get(PROBE).header("Authorization", bearer(accessTokenFor(ownerA))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", containsInAnyOrder(oA, a1Id, m1, m2)));

        mockMvc.perform(get(PROBE).header("Authorization", bearer(accessTokenFor(adminA1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", containsInAnyOrder(a1Id, m1)));

        mockMvc.perform(get(PROBE).header("Authorization", bearer(accessTokenFor(memberA2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasItem(m2)))
                .andExpect(jsonPath("$", not(hasItem(mB))));

        mockMvc.perform(get(PROBE).header("Authorization", bearer(accessTokenFor(memberB1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", containsInAnyOrder(mB)));

        mockMvc.perform(get(PROBE).header("Authorization", bearer(accessTokenFor(platformAdmin))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasItem(mB)))
                .andExpect(jsonPath("$", hasItem(m1)));
    }

    // ── Subscription guard ────────────────────────────────────────────────────────

    @Test
    @DisplayName("GRACE adds X-Gym-Status; ON_HOLD, BLOCKED and DELETION_SCHEDULED reject with JSON")
    void subscriptionGuard() throws Exception {
        Gym gym = createGym(GymStatus.ACTIVE);
        Branch branch = createBranch(gym);
        String token = accessTokenFor(createUser(Role.MEMBER, gym.getId(), branch.getId(), "ACTIVE", null));

        setGymStatus(gym, GymStatus.GRACE);
        mockMvc.perform(get(PROBE).header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Gym-Status", "GRACE"));

        setGymStatus(gym, GymStatus.ON_HOLD);
        mockMvc.perform(get(PROBE).header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.errorCode").value("GYM_ON_HOLD"));

        setGymStatus(gym, GymStatus.BLOCKED);
        mockMvc.perform(get(PROBE).header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("GYM_BLOCKED"));

        setGymStatus(gym, GymStatus.DELETION_SCHEDULED);
        mockMvc.perform(get(PROBE).header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("GYM_PENDING_DELETION"));

        // A blocked user can still log out (no bearer processing on logout).
        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", bearer(token)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("platform admin is never subject to the subscription guard")
    void platformAdminNotGuarded() throws Exception {
        String token = accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null));
        mockMvc.perform(get(PROBE).header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("X-Gym-Status"));
    }

    private void setGymStatus(Gym gym, GymStatus status) {
        gym.setStatus(status);
        gymRepository.save(gym);
        gymStatusCache.evict(gym.getId());
    }
}
