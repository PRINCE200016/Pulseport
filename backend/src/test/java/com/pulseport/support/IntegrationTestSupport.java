package com.pulseport.support;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.EmailService;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.security.GymStatusCache;
import com.pulseport.security.RateLimitFilter;
import com.pulseport.security.Role;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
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

import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Base for full-stack integration tests: real PostgreSQL (Testcontainers) with the Flyway schema,
 * the real security filter chain and MockMvc. One container and one Spring context are shared by
 * every subclass, so each test creates its own uniquely named data.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(IntegrationTestSupport.TenantProbeController.class)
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
    @Autowired protected GymStatusCache gymStatusCache;

    @BeforeEach
    void resetSharedState() {
        rateLimitFilter.reset();
    }

    protected static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    protected Gym createGym(String status) {
        return gymRepository.save(Gym.builder()
                .name(unique("Gym"))
                .ownerName("Owner")
                .email(unique("gym") + "@example.com")
                .phone("9000000000")
                .status(status)
                .build());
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

        public TenantProbeController(UserRepository userRepository) {
            this.userRepository = userRepository;
        }

        @GetMapping("/api/v1/test/tenant-probe/users")
        public List<Long> visibleUserIds() {
            return userRepository.findAll().stream().map(User::getId).toList();
        }
    }
}
