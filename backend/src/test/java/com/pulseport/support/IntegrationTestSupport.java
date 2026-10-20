package com.pulseport.support;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.notification.EmailService;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.PlanFeature;
import com.pulseport.platform.PlatformSettingsRepository;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.platform.SubscriptionPlanRepository;
import com.pulseport.security.AccountStateCache;
import com.pulseport.security.ApiRateLimitFilter;
import com.pulseport.security.GymStatusCache;
import com.pulseport.security.RateLimitFilter;
import com.pulseport.security.Role;
import com.pulseport.security.TenantGuard;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.containers.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Base for full-stack integration tests: real PostgreSQL (Testcontainers) with the Flyway schema,
 * the real security filter chain and MockMvc. One container and one Spring context are shared by
 * every subclass, so each test creates its own uniquely named data.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({IntegrationTestSupport.TenantProbeController.class, IntegrationTestSupport.TenantProbeService.class,
        IntegrationTestSupport.TenantProbeInnerService.class})
public abstract class IntegrationTestSupport {

    protected static final String PASSWORD = "Correct-Horse-9";

    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("pulseport_it")
            .withUsername("postgres")
            .withPassword("postgres");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", POSTGRES::getDriverClassName);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("pulseport.jwt.secret", () -> "aW50ZWdyYXRpb24tdGVzdC1qd3Qtc2VjcmV0LWF0LWxlYXN0LTMyLWJ5dGVzLWxvbmc=");
        registry.add("pulseport.otp.secret", () -> "integration-test-otp-hmac-secret");
    }

    /** Captures OTP emails synchronously instead of sending them. */
    @MockBean
    protected EmailService emailService;

    @Autowired protected MockMvc mockMvc;
    @Autowired protected UserRepository userRepository;
    @Autowired protected GymRepository gymRepository;
    @Autowired protected BranchRepository branchRepository;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected RateLimitFilter rateLimitFilter;
    @Autowired protected ApiRateLimitFilter apiRateLimitFilter;
    @Autowired protected AccountStateCache accountStateCache;
    @Autowired protected GymStatusCache gymStatusCache;
    @Autowired protected PlatformSettingsRepository platformSettingsRepository;
    @Autowired protected SubscriptionPlanRepository subscriptionPlanRepository;
    @Autowired protected GymSubscriptionRepository gymSubscriptionRepository;

    @BeforeEach
    void resetSharedState() {
        rateLimitFilter.reset();
        apiRateLimitFilter.reset();
        accountStateCache.clear();
    }

    protected static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    protected Gym createGym(GymStatus status) {
        return gymRepository.save(Gym.builder()
                .name(unique("Gym"))
                .ownerName("Owner")
                .email(unique("gym") + "@example.com")
                .phone("9000000000")
                .status(status)
                .build());
    }

    /**
     * Puts the gym on a fresh plan with exactly these Phase 7 features (D48), with an ACTIVE
     * subscription covering today; earlier subscriptions are cancelled.
     */
    protected SubscriptionPlan subscribeGym(Gym gym, PlanFeature... features) {
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(10)
                .features(new ArrayList<>(PlanFeature.codes(List.of(features)))).build());
        gymSubscriptionRepository.findByGymIdOrderByStartDateDescIdDesc(gym.getId()).forEach(s -> {
            s.setStatus(SubscriptionStatus.CANCELLED);
            gymSubscriptionRepository.save(s);
        });
        LocalDate today = LocalDate.now(ZoneId.of(gym.getTimezone()));
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(today.minusDays(5)).endDate(today.plusDays(25)).graceEndDate(today.plusDays(32))
                .status(SubscriptionStatus.ACTIVE).amountPaid(new BigDecimal("999.00")).build());
        return plan;
    }

    protected Branch createBranch(Gym gym) {
        return branchRepository.save(Branch.builder()
                .gymId(gym.getId())
                .name(unique("Branch"))
                .memberQrToken(UUID.randomUUID().toString())
                .build());
    }

    protected User createUser(Role role, Long gymId, Long branchId, String status, String phone) {
        return userRepository.save(User.builder()
                .role(role)
                .gymId(gymId)
                .branchId(branchId)
                .fullName(unique("User"))
                .email(unique(role.name().toLowerCase()) + "@example.com")
                .phone(phone)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .status(status)
                .build());
    }

    /** Builds the standard two-gym fixture (plan 10.3); all users ACTIVE with password {@link #PASSWORD}. */
    protected TenantFixture createTenantFixture() {
        return new TenantFixture(createFixtureGym(), createFixtureGym());
    }

    private TenantFixture.GymData createFixtureGym() {
        Gym gym = createGym(GymStatus.ACTIVE);
        User owner = createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null);
        return new TenantFixture.GymData(gym, owner, createFixtureBranch(gym), createFixtureBranch(gym));
    }

    private TenantFixture.BranchData createFixtureBranch(Gym gym) {
        Branch branch = createBranch(gym);
        User admin = createUser(Role.BRANCH_ADMIN, gym.getId(), branch.getId(), "ACTIVE", null);
        List<User> members = java.util.stream.IntStream.range(0, 3)
                .mapToObj(i -> createUser(Role.MEMBER, gym.getId(), branch.getId(), "ACTIVE", null))
                .toList();
        return new TenantFixture.BranchData(branch, admin, members);
    }

    protected String registrationToken() {
        return platformSettingsRepository.findAll().get(0).getGymRegistrationToken();
    }

    /** JSON body for POST /public/gym-registration/{token}. */
    protected static String gymRegistrationJson(String gymName, String ownerEmail, String ownerPhone) {
        return """
                {
                  "gym": {"name": "%s", "address": "12 MG Road", "city": "Pune", "state": "Maharashtra"},
                  "firstBranch": {"name": "Main Branch", "address": "12 MG Road", "city": "Pune", "phone": "9876500001"},
                  "owner": {"fullName": "Asha Kulkarni", "email": "%s", "phone": "%s", "password": "%s"}
                }
                """.formatted(gymName, ownerEmail, ownerPhone, PASSWORD);
    }

    /** Registers a gym from a unique client IP so the per-IP registration limit never interferes. */
    protected ResultActions registerGym(String gymName, String ownerEmail) throws Exception {
        return mockMvc.perform(post("/api/v1/public/gym-registration/{token}", registrationToken())
                .header("X-Forwarded-For", "198.51.100." + UUID.randomUUID().hashCode())
                .contentType(MediaType.APPLICATION_JSON)
                .content(gymRegistrationJson(gymName, ownerEmail, "9876543210")));
    }

    protected ResultActions login(String identifier, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"%s\",\"password\":\"%s\"}".formatted(identifier, password)));
    }

    protected String accessTokenFor(User user) throws Exception {
        String body = login(user.getEmail(), PASSWORD).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.accessToken");
    }

    protected static String bearer(String token) {
        return "Bearer " + token;
    }

    /**
     * Test-only protected endpoint that lists users through a plain repository query, with no
     * hand-written tenant condition. Whatever it returns is exactly what the Hibernate tenant
     * filters let through for the caller.
     */
    @RestController
    public static class TenantProbeController {

        private final UserRepository userRepository;
        private final TenantProbeService tenantProbeService;
        private final TenantGuard tenantGuard;
        private final Executor mailTaskExecutor;

        public TenantProbeController(UserRepository userRepository,
                                     TenantProbeService tenantProbeService,
                                     TenantGuard tenantGuard,
                                     @Qualifier("mailTaskExecutor") Executor mailTaskExecutor) {
            this.userRepository = userRepository;
            this.tenantProbeService = tenantProbeService;
            this.tenantGuard = tenantGuard;
            this.mailTaskExecutor = mailTaskExecutor;
        }

        @GetMapping("/api/v1/test/tenant-probe/users")
        public List<Long> visibleUserIds() {
            return userRepository.findAll().stream().map(User::getId).toList();
        }

        /** Same query inside a REQUIRES_NEW transaction, which gets its own EntityManager. */
        @GetMapping("/api/v1/test/tenant-probe/users-requires-new")
        public List<Long> visibleUserIdsInNewTransaction() {
            return tenantProbeService.visibleUserIdsInNewTransaction();
        }

        /** Same query on the async mail executor thread. */
        @GetMapping("/api/v1/test/tenant-probe/users-async")
        public List<Long> visibleUserIdsAsync() throws Exception {
            return CompletableFuture.supplyAsync(
                    () -> userRepository.findAll().stream().map(User::getId).toList(), mailTaskExecutor).get();
        }

        /** Find-by-id path: Hibernate filters do not apply to find(), so TenantGuard must return 404. */
        @GetMapping("/api/v1/test/tenant-probe/users/{id}")
        public Long userById(@PathVariable Long id) {
            User user = userRepository.findById(id).orElse(null);
            return tenantGuard.check(user, User::getGymId, User::getBranchId).getId();
        }
    }

    /**
     * Starts an outer transaction and calls a REQUIRES_NEW method on another bean. The outer
     * transaction is what forces Spring to suspend the request EntityManager and open a new one.
     */
    @Service
    public static class TenantProbeService {

        private final TenantProbeInnerService inner;

        public TenantProbeService(TenantProbeInnerService inner) {
            this.inner = inner;
        }

        @Transactional(readOnly = true)
        public List<Long> visibleUserIdsInNewTransaction() {
            return inner.visibleUserIdsRequiresNew();
        }
    }

    @Service
    public static class TenantProbeInnerService {

        private final UserRepository userRepository;

        public TenantProbeInnerService(UserRepository userRepository) {
            this.userRepository = userRepository;
        }

        @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
        public List<Long> visibleUserIdsRequiresNew() {
            return userRepository.findAll().stream().map(User::getId).toList();
        }
    }
}
