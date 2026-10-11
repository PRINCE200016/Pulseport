package com.pulseport.platform;

import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GymSubscriptionIntegrationTest extends IntegrationTestSupport {

    private static final String SUBSCRIPTIONS = "/api/v1/platform/gyms/{gymId}/subscriptions";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private User platformAdmin;
    private String adminToken;
    private SubscriptionPlan monthly;

    @BeforeEach
    void setUp() throws Exception {
        platformAdmin = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);
        adminToken = bearer(accessTokenFor(platformAdmin));
        monthly = plan(3, true);
    }

    // ── Dates (D11) ───────────────────────────────────────────────────────────────

    @Test
    @DisplayName("early renewal of an ACTIVE gym starts the day after the current end; gym stays ACTIVE")
    void earlyRenewal() throws Exception {
        Gym gym = gymWithSubscription(GymStatus.ACTIVE, TODAY.plusDays(20));
        LocalDate expectedStart = TODAY.plusDays(21);

        record(gym, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.subscription.startDate").value(expectedStart.toString()))
                .andExpect(jsonPath("$.data.subscription.endDate").value(expectedStart.plusMonths(1).minusDays(1).toString()))
                .andExpect(jsonPath("$.data.subscription.graceEndDate").value(expectedStart.plusMonths(1).plusDays(6).toString()))
                .andExpect(jsonPath("$.data.subscription.planName").value(monthly.getName()))
                .andExpect(jsonPath("$.data.gymStatus").value("ACTIVE"));

        List<AuditLog> gymAudit = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("GYM", gym.getId());
        assertThat(gymAudit).isEmpty(); // no status change
        GymSubscription created = latest(gym);
        AuditLog recorded = auditLogRepository
                .findByTargetTypeAndTargetIdOrderByIdAsc("GYM_SUBSCRIPTION", created.getId()).get(0);
        assertThat(recorded.getAction()).isEqualTo("SUBSCRIPTION_RECORDED");
        assertThat(recorded.getGymId()).isEqualTo(gym.getId());
        assertThat(recorded.getActorUserId()).isEqualTo(platformAdmin.getId());
        assertThat(recorded.getDetails()).containsEntry("startDate", expectedStart.toString());
        assertThat(created.getCreatedBy()).isEqualTo(platformAdmin.getId());
        assertThat(created.getAmountPaid()).isEqualByComparingTo("1499.00");
    }

    @Test
    @DisplayName("renewal during grace continues from the old end date and returns the gym to ACTIVE")
    void renewalDuringGrace() throws Exception {
        Gym gym = gymWithSubscription(GymStatus.GRACE, TODAY.minusDays(3));

        record(gym, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.subscription.startDate").value(TODAY.minusDays(2).toString()))
                .andExpect(jsonPath("$.data.gymStatus").value("ACTIVE"));

        assertThat(gymRepository.findById(gym.getId()).orElseThrow().getStatus()).isEqualTo(GymStatus.ACTIVE);
        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("GYM", gym.getId()))
                .extracting(AuditLog::getAction).containsExactly("GYM_RENEWED");
    }

    @Test
    @DisplayName("renewal on the last grace day is still continuous (prevents blocking)")
    void renewalOnLastGraceDay() throws Exception {
        Gym gym = gymWithSubscription(GymStatus.GRACE, TODAY.minusDays(7)); // grace ends today

        record(gym, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.subscription.startDate").value(TODAY.minusDays(6).toString()))
                .andExpect(jsonPath("$.data.gymStatus").value("ACTIVE"));
    }

    @Test
    @DisplayName("renewal of a BLOCKED gym after grace starts today and restores login immediately")
    void renewalFromBlockedRestoresAccess() throws Exception {
        Gym gym = gymWithSubscription(GymStatus.ACTIVE, TODAY.minusDays(30));
        User owner = createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null);
        String ownerToken = bearer(accessTokenFor(owner)); // issued while ACTIVE
        setStatus(gym, GymStatus.BLOCKED);

        login(owner.getEmail(), PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("GYM_BLOCKED"));
        mockMvc.perform(get("/api/v1/test/tenant-probe/users").header("Authorization", ownerToken))
                .andExpect(jsonPath("$.errorCode").value("GYM_BLOCKED")); // status now cached as BLOCKED

        record(gym, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.subscription.startDate").value(TODAY.toString()))
                .andExpect(jsonPath("$.data.gymStatus").value("ACTIVE"));

        login(owner.getEmail(), PASSWORD).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/test/tenant-probe/users").header("Authorization", ownerToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("explicit start date: overlapping the current coverage -> 400; after it -> used as given")
    void explicitStartDate() throws Exception {
        Gym gym = gymWithSubscription(GymStatus.ACTIVE, TODAY.plusDays(10));

        record(gym, TODAY.plusDays(10))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("startDate"));
        record(gym, TODAY.plusDays(15))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.subscription.startDate").value(TODAY.plusDays(15).toString()));
    }

    // ── Plan rules ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("downgrade below the active branch count -> 422 PLAN_LIMIT_REACHED; nothing recorded")
    void downgradeLimit() throws Exception {
        Gym gym = gymWithSubscription(GymStatus.ACTIVE, TODAY.plusDays(5));
        activeBranches(gym, 3);
        SubscriptionPlan small = plan(2, true);

        recordWithPlan(gym, small.getId())
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("PLAN_LIMIT_REACHED"));
        assertThat(gymSubscriptionRepository.findByGymIdOrderByCreatedAtDesc(gym.getId())).hasSize(1);

        recordWithPlan(gym, plan(3, true).getId()).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("inactive plan -> 400 VALIDATION_ERROR on planId")
    void inactivePlanRejected() throws Exception {
        Gym gym = gymWithSubscription(GymStatus.ACTIVE, TODAY.plusDays(5));
        recordWithPlan(gym, plan(3, false).getId())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("planId"));
    }

    @Test
    @DisplayName("PENDING, REJECTED and deletion-stage gyms cannot receive a subscription -> 422")
    void nonRenewableStatuses() throws Exception {
        for (GymStatus status : List.of(GymStatus.PENDING, GymStatus.REJECTED,
                GymStatus.DELETION_SCHEDULED, GymStatus.DELETED)) {
            record(createGym(status), null)
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));
        }
    }

    @Test
    @DisplayName("validation: amountPaid and planId are required")
    void validation() throws Exception {
        Gym gym = gymWithSubscription(GymStatus.ACTIVE, TODAY.plusDays(5));
        mockMvc.perform(post(SUBSCRIPTIONS, gym.getId()).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field").value(
                        org.hamcrest.Matchers.containsInAnyOrder("planId", "amountPaid")));
    }

    // ── History and roles ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("history lists periods newest first with plan names; unknown gym -> 404")
    void history() throws Exception {
        Gym gym = gymWithSubscription(GymStatus.ACTIVE, TODAY.plusDays(3));
        record(gym, null).andExpect(status().isCreated());

        mockMvc.perform(get(SUBSCRIPTIONS, gym.getId()).header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(2))
                .andExpect(jsonPath("$.data.items[0].startDate").value(TODAY.plusDays(4).toString()))
                .andExpect(jsonPath("$.data.items[0].planName").value(monthly.getName()))
                .andExpect(jsonPath("$.data.items[1].endDate").value(TODAY.plusDays(3).toString()));

        mockMvc.perform(get(SUBSCRIPTIONS, Long.MAX_VALUE).header("Authorization", adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("only the Platform Admin can read or record subscriptions")
    void roles() throws Exception {
        Gym gym = gymWithSubscription(GymStatus.ACTIVE, TODAY.plusDays(5));
        String ownerToken = bearer(accessTokenFor(createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null)));

        mockMvc.perform(get(SUBSCRIPTIONS, gym.getId()).header("Authorization", ownerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(SUBSCRIPTIONS, gym.getId()).header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\": %d, \"amountPaid\": 1}".formatted(monthly.getId())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(SUBSCRIPTIONS, gym.getId())).andExpect(status().isUnauthorized());
    }

    // ── helpers ───────────────────────────────────────────────────────────────────

    /** Gym with one ACTIVE monthly subscription ending on endDate (7 grace days). */
    private Gym gymWithSubscription(GymStatus status, LocalDate endDate) {
        Gym gym = createGym(status);
        gymSubscriptionRepository.save(GymSubscription.builder()
                .gymId(gym.getId()).planId(monthly.getId())
                .startDate(endDate.minusMonths(1).plusDays(1)).endDate(endDate).graceEndDate(endDate.plusDays(7))
                .status(SubscriptionStatus.ACTIVE).build());
        return gym;
    }

    private void activeBranches(Gym gym, int count) {
        for (int i = 0; i < count; i++) {
            Branch branch = createBranch(gym);
            branch.setStatus(BranchStatus.ACTIVE);
            branchRepository.save(branch);
        }
    }

    private void setStatus(Gym gym, GymStatus status) {
        Gym fresh = gymRepository.findById(gym.getId()).orElseThrow();
        fresh.setStatus(status);
        gymRepository.save(fresh);
        gymStatusCache.evict(gym.getId());
    }

    private GymSubscription latest(Gym gym) {
        return gymSubscriptionRepository.findFirstByGymIdAndStatusOrderByEndDateDescIdDesc(
                gym.getId(), SubscriptionStatus.ACTIVE).orElseThrow();
    }

    private SubscriptionPlan plan(int maxBranches, boolean active) {
        return subscriptionPlanRepository.save(SubscriptionPlan.builder()
                .name(unique("Plan")).billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("1499.00"))
                .maxBranches(maxBranches).isActive(active).build());
    }

    private ResultActions record(Gym gym, LocalDate startDate) throws Exception {
        String start = startDate == null ? "" : ", \"startDate\": \"%s\"".formatted(startDate);
        return mockMvc.perform(post(SUBSCRIPTIONS, gym.getId()).header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"planId\": %d, \"amountPaid\": 1499.00, \"paymentNote\": \"UPI\"%s}"
                        .formatted(monthly.getId(), start)));
    }

    private ResultActions recordWithPlan(Gym gym, Long planId) throws Exception {
        return mockMvc.perform(post(SUBSCRIPTIONS, gym.getId()).header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"planId\": %d, \"amountPaid\": 1499.00}".formatted(planId)));
    }
}
