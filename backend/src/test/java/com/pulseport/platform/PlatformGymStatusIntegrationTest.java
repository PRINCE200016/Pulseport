package com.pulseport.platform;

import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Arrays;
import java.util.List;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static com.pulseport.gym.GymStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PlatformGymStatusIntegrationTest extends IntegrationTestSupport {

    private static final String PATH = "/api/v1/platform/gyms/{gymId}/{action}";

    /** Spec 4.6 side paths, as exposed over HTTP. */
    private static final Map<String, Set<GymStatus>> ALLOWED = Map.of(
            "hold", EnumSet.of(ACTIVE, GRACE),
            "block", EnumSet.of(ACTIVE, GRACE, ON_HOLD),
            "activate", EnumSet.of(GRACE, ON_HOLD, BLOCKED));
    private static final Map<String, GymStatus> TARGET = Map.of("hold", ON_HOLD, "block", BLOCKED, "activate", ACTIVE);

    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;

    private User platformAdmin;
    private String adminToken;

    @BeforeEach
    void admin() throws Exception {
        platformAdmin = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);
        adminToken = bearer(accessTokenFor(platformAdmin));
    }

    static Stream<Arguments> everyActionFromEveryStatus() {
        return Stream.of("hold", "block", "activate")
                .flatMap(action -> Arrays.stream(GymStatus.values()).map(status -> Arguments.of(action, status)));
    }

    @ParameterizedTest(name = "{0} from {1}")
    @MethodSource("everyActionFromEveryStatus")
    @DisplayName("allowed transitions return the new status; all others 422 INVALID_STATUS_TRANSITION")
    void transitionTableOverHttp(String action, GymStatus from) throws Exception {
        Gym gym = coveredGym(from);

        var result = mockMvc.perform(patch(PATH, gym.getId(), action).header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"Payment overdue\"}"));

        if (ALLOWED.get(action).contains(from)) {
            result.andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value(TARGET.get(action).name()));
            assertThat(gymRepository.findById(gym.getId()).orElseThrow().getStatus()).isEqualTo(TARGET.get(action));
        } else {
            result.andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));
            assertThat(gymRepository.findById(gym.getId()).orElseThrow().getStatus()).isEqualTo(from);
        }
    }

    @Test
    @DisplayName("hold, block and activate take effect immediately for users who are already logged in")
    void immediateEffect() throws Exception {
        Gym gym = coveredGym(ACTIVE);
        Branch branch = createBranch(gym);
        String memberToken = bearer(accessTokenFor(createUser(Role.MEMBER, gym.getId(), branch.getId(), "ACTIVE", null)));
        mockMvc.perform(get("/api/v1/test/tenant-probe/users").header("Authorization", memberToken))
                .andExpect(status().isOk()); // warms the gym status cache with ACTIVE

        change(gym, "hold", "{\"reason\": \"Investigating complaint\"}");
        mockMvc.perform(get("/api/v1/test/tenant-probe/users").header("Authorization", memberToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("GYM_ON_HOLD"));

        change(gym, "block", "{\"reason\": \"Unpaid\"}");
        mockMvc.perform(get("/api/v1/test/tenant-probe/users").header("Authorization", memberToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("GYM_BLOCKED"));

        change(gym, "activate", null);
        mockMvc.perform(get("/api/v1/test/tenant-probe/users").header("Authorization", memberToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("hold and block require a reason; activate accepts no body or an optional note")
    void reasons() throws Exception {
        Gym gym = coveredGym(ACTIVE);
        for (String action : new String[]{"hold", "block"}) {
            mockMvc.perform(patch(PATH, gym.getId(), action).header("Authorization", adminToken)
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));
        }
        assertThat(gymRepository.findById(gym.getId()).orElseThrow().getStatus()).isEqualTo(ACTIVE);

        change(gym, "block", "{\"reason\": \"Unpaid\"}");
        change(gym, "activate", "{\"note\": \"Paid in cash at office\"}");
        assertThat(gymRepository.findById(gym.getId()).orElseThrow().getStatus()).isEqualTo(ACTIVE);
    }

    @Test
    @DisplayName("each change writes an audit row with actor, from, to and reason; block sets blockedAt")
    void auditAndTimestamps() throws Exception {
        Gym gym = coveredGym(ACTIVE);

        change(gym, "block", "{\"reason\": \"Chargeback\"}")
                .andExpect(jsonPath("$.data.blockedAt").isNotEmpty());

        AuditLog row = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("GYM", gym.getId()).get(0);
        assertThat(row.getAction()).isEqualTo("GYM_BLOCKED");
        assertThat(row.getActorUserId()).isEqualTo(platformAdmin.getId());
        assertThat(row.getDetails()).containsEntry("from", "ACTIVE").containsEntry("to", "BLOCKED")
                .containsEntry("reason", "Chargeback");
    }

    @Test
    @DisplayName("only the Platform Admin may change gym status; unknown gym -> 404")
    void rolesAndNotFound() throws Exception {
        Gym gym = coveredGym(ACTIVE);
        String ownerToken = bearer(accessTokenFor(createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null)));

        mockMvc.perform(patch(PATH, gym.getId(), "activate").header("Authorization", ownerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
        mockMvc.perform(patch(PATH, gym.getId(), "block").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\": \"x\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch(PATH, Long.MAX_VALUE, "activate").header("Authorization", adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
    }

    // ── Activate computes the status from coverage ────────────────────────────────

    @Test
    @DisplayName("activate: coverage still running -> ACTIVE (from ON_HOLD, BLOCKED, or a stale GRACE)")
    void activateWithCoverage() throws Exception {
        for (GymStatus from : List.of(ON_HOLD, BLOCKED, GRACE)) {
            Gym gym = gymEnding(from, TODAY.plusDays(3));
            change(gym, "activate", null).andExpect(jsonPath("$.data.status").value("ACTIVE"));
        }
    }

    @Test
    @DisplayName("activate: coverage ended but within grace -> GRACE, audited as GYM_ACTIVATED to GRACE")
    void activateWithinGrace() throws Exception {
        for (GymStatus from : List.of(ON_HOLD, BLOCKED)) {
            Gym gym = gymEnding(from, TODAY.minusDays(2)); // grace ends TODAY + 5
            change(gym, "activate", null).andExpect(jsonPath("$.data.status").value("GRACE"));
            AuditLog row = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("GYM", gym.getId()).get(0);
            assertThat(row.getAction()).isEqualTo("GYM_ACTIVATED");
            assertThat(row.getDetails()).containsEntry("from", from.name()).containsEntry("to", "GRACE");
        }
        // Last grace day still counts as within grace.
        change(gymEnding(BLOCKED, TODAY.minusDays(7)), "activate", null)
                .andExpect(jsonPath("$.data.status").value("GRACE"));
    }

    @Test
    @DisplayName("activate: grace ended -> 422 'Coverage has ended. Record a renewal first.'; status unchanged")
    void activateAfterGrace() throws Exception {
        for (Gym gym : List.of(gymEnding(BLOCKED, TODAY.minusDays(8)), gymEnding(ON_HOLD, TODAY.minusDays(40)),
                createGym(BLOCKED))) {
            GymStatus before = gym.getStatus();
            mockMvc.perform(patch(PATH, gym.getId(), "activate").header("Authorization", adminToken))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"))
                    .andExpect(jsonPath("$.message").value("Coverage has ended. Record a renewal first."));
            assertThat(gymRepository.findById(gym.getId()).orElseThrow().getStatus()).isEqualTo(before);
        }
    }

    @Test
    @org.junit.jupiter.api.DisplayName("activating a PENDING or REJECTED gym names the status instead of talking about coverage")
    void activatePendingOrRejected() throws Exception {
        for (GymStatus status : List.of(GymStatus.PENDING, GymStatus.REJECTED)) {
            Gym gym = createGym(status);
            mockMvc.perform(patch(PATH, gym.getId(), "activate").header("Authorization", adminToken))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"))
                    .andExpect(jsonPath("$.message").value("Cannot activate a gym that is " + status));
        }
    }

    @Test
    @DisplayName("activate: a GRACE gym still within grace has nothing to activate -> 422")
    void activateGraceWithinGrace() throws Exception {
        Gym gym = gymEnding(GRACE, TODAY.minusDays(2));
        mockMvc.perform(patch(PATH, gym.getId(), "activate").header("Authorization", adminToken))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Gym is already GRACE"));
    }

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    /** Gym whose ACTIVE subscription covers today, so activate lands on ACTIVE. */
    private Gym coveredGym(GymStatus status) {
        return gymEnding(status, TODAY.plusDays(20));
    }

    /** Gym with one ACTIVE subscription ending on endDate and a 7-day grace period. */
    private Gym gymEnding(GymStatus status, LocalDate endDate) {
        Gym gym = createGym(status);
        com.pulseport.platform.SubscriptionPlan plan = subscriptionPlanRepository.save(
                com.pulseport.platform.SubscriptionPlan.builder().name(unique("Plan"))
                        .billingCycle(com.pulseport.platform.BillingCycle.MONTHLY).price(new BigDecimal("999.00")).build());
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(endDate.minusDays(29)).endDate(endDate).graceEndDate(endDate.plusDays(7))
                .status(SubscriptionStatus.ACTIVE).build());
        return gym;
    }

    private org.springframework.test.web.servlet.ResultActions change(Gym gym, String action, String body) throws Exception {
        var request = patch(PATH, gym.getId(), action).header("Authorization", adminToken);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(request).andExpect(status().isOk());
    }
}
