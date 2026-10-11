package com.pulseport.gym;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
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
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M2.1 branches: plan limit (BR-09), deactivation (BR-13), tenant isolation (10.2) and roles. */
class OwnerBranchIntegrationTest extends IntegrationTestSupport {

    private static final String BRANCHES = "/api/v1/owner/branches";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private String ownerA;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture(); // each gym: 2 active branches
        approve(fx.gymA().gym(), 3);
        approve(fx.gymB().gym(), 3);
        ownerA = accessTokenFor(fx.gymA().owner());
    }

    /** Gives the gym the code an approved gym has, and a current subscription on a plan with maxBranches. */
    private void approve(Gym gym, int maxBranches) {
        gym.setGymCode("T" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase());
        gymRepository.save(gym);
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(maxBranches).build());
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(TODAY.minusDays(5)).endDate(TODAY.plusDays(25)).graceEndDate(TODAY.plusDays(32))
                .status(SubscriptionStatus.ACTIVE).amountPaid(new BigDecimal("999.00")).build());
    }

    private static String branchJson(String name, String phone) {
        return """
                {"name": "%s", "address": "4 FC Road", "city": "Pune", "phone": %s}
                """.formatted(name, phone == null ? "null" : "\"" + phone + "\"");
    }

    private ResultActions createBranch(String token, String name) throws Exception {
        return mockMvc.perform(post(BRANCHES).header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(branchJson(name, "9876500011")));
    }

    private ResultActions changeStatus(String token, Long branchId, String status) throws Exception {
        return mockMvc.perform(patch(BRANCHES + "/{id}/status", branchId).header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"" + status + "\"}"));
    }

    @Test
    @DisplayName("owner lists only the branches of their own gym")
    void listIsTenantScoped() throws Exception {
        mockMvc.perform(get(BRANCHES).header("Authorization", bearer(ownerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].id").value(fx.gymA().branch1().branch().getId()))
                .andExpect(jsonPath("$.data.items[1].id").value(fx.gymA().branch2().branch().getId()))
                .andExpect(jsonPath("$.data.totalItems").value(2));

        changeStatus(ownerA, fx.gymA().branch2().branch().getId(), "INACTIVE").andExpect(status().isOk());
        mockMvc.perform(get(BRANCHES).param("status", "INACTIVE").header("Authorization", bearer(ownerA)))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].status").value("INACTIVE"));
    }

    @Test
    @DisplayName("create issues the branch code and a QR token, is audited, and stops at max_branches")
    void createUpToThePlanLimit() throws Exception {
        Gym gym = fx.gymA().gym();
        String body = createBranch(ownerA, "Kothrud")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.branchCode", startsWith(gym.getGymCode() + "-B")))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.attendanceEnabled").value(false))
                .andExpect(jsonPath("$.data.memberQrToken").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        Long id = ((Number) JsonPath.read(body, "$.data.id")).longValue();

        Branch saved = branchRepository.findById(id).orElseThrow();
        assertThat(saved.getMemberQrToken()).matches("[0-9a-f]{64}");
        List<AuditLog> audit = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("BRANCH", id);
        assertThat(audit).extracting(AuditLog::getAction).containsExactly("BRANCH_CREATED");
        assertThat(audit.get(0).getGymId()).isEqualTo(gym.getId());

        // 3 of 3 active branches now: one more is refused
        createBranch(ownerA, "Baner")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("PLAN_LIMIT_REACHED"));
        assertThat(branchRepository.countByGymIdAndStatus(gym.getId(), BranchStatus.ACTIVE)).isEqualTo(3);
    }

    @Test
    @DisplayName("two simultaneous creates for the last slot: exactly one succeeds")
    void lastSlotIsNotTakenTwice() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> create = () -> createBranch(ownerA, unique("Race")).andReturn().getResponse().getStatus();
            List<Future<Integer>> results = pool.invokeAll(List.of(create, create));
            List<Integer> statuses = List.of(results.get(0).get(), results.get(1).get());
            assertThat(statuses).containsExactlyInAnyOrder(201, 422);
        } finally {
            pool.shutdownNow();
        }
        assertThat(branchRepository.countByGymIdAndStatus(fx.gymA().gym().getId(), BranchStatus.ACTIVE)).isEqualTo(3);
    }

    @Test
    @DisplayName("a gym without a current subscription cannot add branches")
    void noSubscriptionNoBranch() throws Exception {
        Gym gym = createGym(GymStatus.ACTIVE);
        gym.setGymCode("T" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase());
        gymRepository.save(gym);
        User owner = createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null);

        createBranch(accessTokenFor(owner), "First")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("PLAN_LIMIT_REACHED"));
    }

    @Test
    @DisplayName("deactivating a branch locks out its admin and members at once; reactivation restores access")
    void deactivationLocksOutBranchUsers() throws Exception {
        TenantFixture.BranchData closing = fx.gymA().branch1();
        String adminToken = accessTokenFor(closing.admin());
        String memberToken = accessTokenFor(closing.members().get(0));
        String otherAdminToken = accessTokenFor(fx.gymA().branch2().admin());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(adminToken))).andExpect(status().isOk());

        changeStatus(ownerA, closing.branch().getId(), "INACTIVE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));

        // Existing tokens stop working on the next request
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(adminToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("BRANCH_INACTIVE"));
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(memberToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("BRANCH_INACTIVE"));
        login(closing.admin().getEmail(), PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("BRANCH_INACTIVE"));
        // Other branch and the owner are unaffected
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(otherAdminToken))).andExpect(status().isOk());
        mockMvc.perform(get(BRANCHES).header("Authorization", bearer(ownerA))).andExpect(status().isOk());

        changeStatus(ownerA, closing.branch().getId(), "ACTIVE").andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(adminToken))).andExpect(status().isOk());

        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("BRANCH", closing.branch().getId()))
                .extracting(AuditLog::getAction).containsExactly("BRANCH_STATUS_CHANGED", "BRANCH_STATUS_CHANGED");
    }

    @Test
    @DisplayName("reactivating counts against the limit; repeating the current status is rejected")
    void reactivationRespectsTheLimit() throws Exception {
        Long branch1 = fx.gymA().branch1().branch().getId();
        changeStatus(ownerA, branch1, "INACTIVE").andExpect(status().isOk());
        createBranch(ownerA, "Wakad").andExpect(status().isCreated());
        createBranch(ownerA, "Hinjewadi").andExpect(status().isCreated()); // 3 active again

        changeStatus(ownerA, branch1, "ACTIVE")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("PLAN_LIMIT_REACHED"));
        changeStatus(ownerA, branch1, "INACTIVE")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    @DisplayName("detail, update and settings of the owner's own branch")
    void updateOwnBranch() throws Exception {
        Long id = fx.gymA().branch1().branch().getId();
        mockMvc.perform(put(BRANCHES + "/{id}", id).header("Authorization", bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON).content(branchJson("Aundh Central", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Aundh Central"))
                .andExpect(jsonPath("$.data.phone").doesNotExist());

        mockMvc.perform(patch(BRANCHES + "/{id}/settings", id).header("Authorization", bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"attendanceEnabled\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attendanceEnabled").value(true));

        mockMvc.perform(get(BRANCHES + "/{id}", id).header("Authorization", bearer(ownerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Aundh Central"))
                .andExpect(jsonPath("$.data.attendanceEnabled").value(true));

        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("BRANCH", id))
                .extracting(AuditLog::getAction).containsExactly("BRANCH_UPDATED", "BRANCH_SETTINGS_UPDATED");
    }

    @Test
    @DisplayName("owner of gym A gets 404 for every operation on a branch of gym B")
    void otherGymsBranchIsNotFound() throws Exception {
        Long foreign = fx.gymB().branch1().branch().getId();
        mockMvc.perform(get(BRANCHES + "/{id}", foreign).header("Authorization", bearer(ownerA)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
        mockMvc.perform(put(BRANCHES + "/{id}", foreign).header("Authorization", bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON).content(branchJson("Hijack", null)))
                .andExpect(status().isNotFound());
        changeStatus(ownerA, foreign, "INACTIVE").andExpect(status().isNotFound());
        mockMvc.perform(patch(BRANCHES + "/{id}/settings", foreign).header("Authorization", bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"attendanceEnabled\": true}"))
                .andExpect(status().isNotFound());

        Branch untouched = branchRepository.findById(foreign).orElseThrow();
        assertThat(untouched.getStatus()).isEqualTo(BranchStatus.ACTIVE);
        assertThat(untouched.getName()).isEqualTo(fx.gymB().branch1().branch().getName());
    }

    @Test
    @DisplayName("invalid input is rejected with field errors")
    void validation() throws Exception {
        mockMvc.perform(post(BRANCHES).header("Authorization", bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON).content(branchJson(" ", "12345")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'name')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'phone')]").exists());
        changeStatus(ownerA, fx.gymA().branch1().branch().getId(), "CLOSED").andExpect(status().isBadRequest());
        mockMvc.perform(get(BRANCHES).param("status", "CLOSED").header("Authorization", bearer(ownerA)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("only the Gym Owner may use /owner/branches")
    void roleMatrix() throws Exception {
        for (User user : List.of(fx.gymA().branch1().admin(), fx.gymA().branch1().members().get(0),
                createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))) {
            String token = accessTokenFor(user);
            mockMvc.perform(get(BRANCHES).header("Authorization", bearer(token)))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
            createBranch(token, "Nope").andExpect(status().isForbidden());
        }
        mockMvc.perform(get(BRANCHES)).andExpect(status().isUnauthorized());
    }
}
