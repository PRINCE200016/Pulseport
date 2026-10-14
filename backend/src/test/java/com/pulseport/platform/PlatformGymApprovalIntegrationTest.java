package com.pulseport.platform;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.platform.dto.ApproveGymRequest;
import com.pulseport.platform.dto.GymDecisionResponse;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PlatformGymApprovalIntegrationTest extends IntegrationTestSupport {

    private static final String APPROVE = "/api/v1/platform/gyms/{gymId}/approve";
    private static final String REJECT = "/api/v1/platform/gyms/{gymId}/reject";

    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private PlatformGymService platformGymService;

    private User platformAdmin;
    private String adminToken;
    private SubscriptionPlan monthlyPlan;

    @BeforeEach
    void setUpAdminAndPlan() throws Exception {
        platformAdmin = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);
        adminToken = bearer(accessTokenFor(platformAdmin));
        monthlyPlan = plan(BillingCycle.MONTHLY, true);
    }

    // ── Approve ───────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("register -> approve -> owner logs in: codes issued, records activated, subscription per D11, email, audit")
    void registerApproveLogin() throws Exception {
        String email = unique("owner") + "@example.com";
        Long gymId = registerPendingGym(email);

        String body = approve(gymId, monthlyPlan.getId(), "2026-11-01", "4999.00", "UPI ref 7781")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Gym approved"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.subscription.startDate").value("2026-11-01"))
                .andExpect(jsonPath("$.data.subscription.endDate").value("2026-11-30"))
                .andExpect(jsonPath("$.data.subscription.graceEndDate").value("2026-12-07"))
                .andExpect(jsonPath("$.data.subscription.planName").value(monthlyPlan.getName()))
                .andReturn().getResponse().getContentAsString();
        String gymCode = JsonPath.read(body, "$.data.gymCode");
        assertThat(gymCode).matches("GYM\\d{4,}");
        assertThat((String) JsonPath.read(body, "$.data.firstBranchCode")).isEqualTo(gymCode + "-B01");

        Gym gym = gymRepository.findById(gymId).orElseThrow();
        assertThat(gym.getStatus()).isEqualTo(GymStatus.ACTIVE);
        assertThat(gym.getApprovedAt()).isNotNull();
        Branch branch = branchRepository.findByGymId(gymId).get(0);
        assertThat(branch.getStatus()).isEqualTo(BranchStatus.ACTIVE);
        assertThat(branch.getBranchCode()).isEqualTo(gymCode + "-B01");
        User owner = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(owner.getStatus()).isEqualTo("ACTIVE");
        assertThat(owner.getApprovedBy()).isEqualTo(platformAdmin.getId());

        GymSubscription subscription = gymSubscriptionRepository.findByGymIdOrderByCreatedAtDesc(gymId).get(0);
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(subscription.getAmountPaid()).isEqualByComparingTo("4999.00");
        assertThat(subscription.getPaymentNote()).isEqualTo("UPI ref 7781");
        assertThat(subscription.getCreatedBy()).isEqualTo(platformAdmin.getId());

        // W3: the onboarding email carries everything the kit needs, including the first branch's join link
        verify(emailService).sendGymApproved(org.mockito.ArgumentMatchers.argThat(w -> w.email().equals(email)
                && w.ownerName().equals("Asha Kulkarni") && w.gymCode().equals(gymCode)
                && w.planName().equals(monthlyPlan.getName()) && w.endDate().equals(LocalDate.of(2026, 11, 30))
                && w.branchJoinUrl() != null && w.branchJoinUrl().contains("/join/")));

        List<AuditLog> audit = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("GYM", gymId);
        assertThat(audit).hasSize(1);
        assertThat(audit.get(0).getAction()).isEqualTo("GYM_APPROVED");
        assertThat(audit.get(0).getActorUserId()).isEqualTo(platformAdmin.getId());
        assertThat(audit.get(0).getActorRole()).isEqualTo("PLATFORM_ADMIN");
        assertThat(audit.get(0).getGymId()).isEqualTo(gymId);
        assertThat(audit.get(0).getDetails())
                .containsEntry("from", "PENDING").containsEntry("to", "ACTIVE")
                .containsEntry("gymCode", gymCode).containsEntry("branchCode", gymCode + "-B01");

        String ownerToken = JsonPath.read(login(email, PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.data.accessToken");
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("GYM_OWNER"));
    }

    @Test
    @DisplayName("yearly plan: end = start + 1 year - 1 day")
    void yearlyPlanDates() throws Exception {
        Long gymId = registerPendingGym(unique("owner") + "@example.com");
        approve(gymId, plan(BillingCycle.YEARLY, true).getId(), "2026-10-10", null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subscription.endDate").value("2027-10-09"))
                .andExpect(jsonPath("$.data.subscription.graceEndDate").value("2027-10-16"));
    }

    @Test
    @DisplayName("approving a gym that is not PENDING -> 422 INVALID_STATUS_TRANSITION, nothing changes")
    void approveNonPending() throws Exception {
        Long gymId = registerPendingGym(unique("owner") + "@example.com");
        String firstCode = JsonPath.read(approve(gymId, monthlyPlan.getId(), "2026-11-01", null, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.data.gymCode");

        approve(gymId, monthlyPlan.getId(), "2026-12-01", null, null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));

        assertThat(gymRepository.findById(gymId).orElseThrow().getGymCode()).isEqualTo(firstCode);
        assertThat(gymSubscriptionRepository.findByGymIdOrderByCreatedAtDesc(gymId)).hasSize(1);
        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("GYM", gymId)).hasSize(1);
    }

    @Test
    @DisplayName("inactive or unknown plan -> 400 VALIDATION_ERROR on planId; gym stays PENDING with no codes")
    void planMustBeAssignable() throws Exception {
        Long gymId = registerPendingGym(unique("owner") + "@example.com");

        approve(gymId, plan(BillingCycle.MONTHLY, false).getId(), "2026-11-01", null, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("planId"));
        approve(gymId, Long.MAX_VALUE, "2026-11-01", null, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("planId"));

        Gym gym = gymRepository.findById(gymId).orElseThrow();
        assertThat(gym.getStatus()).isEqualTo(GymStatus.PENDING);
        assertThat(gym.getGymCode()).isNull();
    }

    @Test
    @DisplayName("unknown gym -> 404; malformed input -> 400 (never 500)")
    void notFoundAndValidation() throws Exception {
        approve(Long.MAX_VALUE, monthlyPlan.getId(), "2026-11-01", null, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));

        Long gymId = registerPendingGym(unique("owner") + "@example.com");
        mockMvc.perform(patch(APPROVE, gymId).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field").value(
                        org.hamcrest.Matchers.containsInAnyOrder("planId", "startDate")));
        mockMvc.perform(patch(APPROVE, gymId).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\": %d, \"startDate\": \"2026-13-45\"}".formatted(monthlyPlan.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        mockMvc.perform(patch(APPROVE, "abc").header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\": 1, \"startDate\": \"2026-11-01\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    // ── Reject ────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("reject: gym and owner REJECTED with reason; owner sees the reason at login; email and audit")
    void rejectFlow() throws Exception {
        String email = unique("owner") + "@example.com";
        Long gymId = registerPendingGym(email);

        reject(gymId, "Address could not be verified")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.rejectionReason").value("Address could not be verified"))
                .andExpect(jsonPath("$.data.gymCode").doesNotExist());

        Gym gym = gymRepository.findById(gymId).orElseThrow();
        assertThat(gym.getStatus()).isEqualTo(GymStatus.REJECTED);
        assertThat(gym.getGymCode()).isNull();
        User owner = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(owner.getStatus()).isEqualTo("REJECTED");

        login(email, PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_REJECTED"))
                .andExpect(jsonPath("$.message").value("Address could not be verified"));

        verify(emailService).sendGymRejected(eq(email), eq("Asha Kulkarni"), anyString(), eq("Address could not be verified"));

        AuditLog audit = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("GYM", gymId).get(0);
        assertThat(audit.getAction()).isEqualTo("GYM_REJECTED");
        assertThat(audit.getDetails()).containsEntry("reason", "Address could not be verified");

        // A rejected gym can be neither rejected again nor approved.
        reject(gymId, "Again").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));
        approve(gymId, monthlyPlan.getId(), "2026-11-01", null, null)
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("reject without a reason -> 400 VALIDATION_ERROR; no email sent")
    void rejectNeedsReason() throws Exception {
        String email = unique("owner") + "@example.com";
        Long gymId = registerPendingGym(email);

        mockMvc.perform(patch(REJECT, gymId).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));
        assertThat(gymRepository.findById(gymId).orElseThrow().getStatus()).isEqualTo(GymStatus.PENDING);
        verify(emailService, never()).sendGymRejected(eq(email), any(), any(), any());
    }

    // ── Roles ─────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("role matrix: anonymous 401; owner, branch admin and member 403; platform admin allowed")
    void roleMatrix() throws Exception {
        TenantFixture fx = createTenantFixture();
        Long gymId = registerPendingGym(unique("owner") + "@example.com");
        String body = "{\"planId\": %d, \"startDate\": \"2026-11-01\"}".formatted(monthlyPlan.getId());

        for (String path : List.of(APPROVE, REJECT)) {
            String payload = path.equals(APPROVE) ? body : "{\"reason\": \"x\"}";
            mockMvc.perform(patch(path, gymId).contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"));
            for (User caller : List.of(fx.gymA().owner(), fx.gymA().branch1().admin(), fx.gymA().branch1().members().get(0))) {
                mockMvc.perform(patch(path, gymId).header("Authorization", bearer(accessTokenFor(caller)))
                                .contentType(MediaType.APPLICATION_JSON).content(payload))
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
            }
        }
        assertThat(gymRepository.findById(gymId).orElseThrow().getStatus()).isEqualTo(GymStatus.PENDING);
        approve(gymId, monthlyPlan.getId(), "2026-11-01", null, null).andExpect(status().isOk());
    }

    // ── Concurrency ───────────────────────────────────────────────────────────────

    @Test
    @DisplayName("concurrent approvals of different gyms get unique gym and branch codes")
    void concurrentApprovalsUniqueCodes() throws Exception {
        List<Long> gymIds = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            gymIds.add(registerPendingGym(unique("owner") + "@example.com"));
        }

        List<GymDecisionResponse> results = runAsPlatformAdmin(gymIds.stream()
                .<Callable<GymDecisionResponse>>map(id -> () -> platformGymService.approve(id, approveRequest()))
                .toList());

        assertThat(results).extracting(GymDecisionResponse::gymCode).doesNotHaveDuplicates().doesNotContainNull();
        assertThat(results).extracting(GymDecisionResponse::firstBranchCode).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("the same gym approved twice at once: exactly one succeeds, the other gets 422")
    void concurrentApprovalOfSameGym() throws Exception {
        Long gymId = registerPendingGym(unique("owner") + "@example.com");

        List<Callable<Object>> tasks = List.of(() -> approveCatching(gymId), () -> approveCatching(gymId));
        List<Object> outcomes = runAsPlatformAdmin(tasks);

        assertThat(outcomes).filteredOn(o -> o instanceof GymDecisionResponse).hasSize(1);
        assertThat(outcomes).filteredOn(o -> o == ErrorCode.INVALID_STATUS_TRANSITION).hasSize(1);
        assertThat(gymSubscriptionRepository.findByGymIdOrderByCreatedAtDesc(gymId)).hasSize(1);
    }

    // ── helpers ───────────────────────────────────────────────────────────────────

    private Object approveCatching(Long gymId) {
        try {
            return platformGymService.approve(gymId, approveRequest());
        } catch (BusinessException e) {
            return e.getErrorCode();
        }
    }

    private ApproveGymRequest approveRequest() {
        return new ApproveGymRequest(monthlyPlan.getId(), LocalDate.of(2026, 11, 1), null, null);
    }

    private <T> List<T> runAsPlatformAdmin(List<? extends Callable<? extends T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<? extends T> task : tasks) {
                futures.add(pool.submit(() -> {
                    TenantContext.set(platformAdmin.getId(), Role.PLATFORM_ADMIN, null, null);
                    try {
                        return task.call();
                    } finally {
                        TenantContext.clear();
                    }
                }));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private Long registerPendingGym(String ownerEmail) throws Exception {
        registerGym(unique("Gym"), ownerEmail).andExpect(status().isCreated());
        return userRepository.findByEmailIgnoreCase(ownerEmail).orElseThrow().getGymId();
    }

    private SubscriptionPlan plan(BillingCycle cycle, boolean active) {
        return subscriptionPlanRepository.save(SubscriptionPlan.builder()
                .name(unique(cycle + " plan")).billingCycle(cycle).price(new BigDecimal("4999.00"))
                .maxBranches(3).isActive(active).build());
    }

    private ResultActions approve(Long gymId, Long planId, String startDate, String amount, String note) throws Exception {
        StringBuilder json = new StringBuilder("{\"planId\": %d, \"startDate\": \"%s\"".formatted(planId, startDate));
        if (amount != null) json.append(", \"amountPaid\": ").append(amount);
        if (note != null) json.append(", \"paymentNote\": \"").append(note).append('"');
        json.append('}');
        return mockMvc.perform(patch(APPROVE, gymId).header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(json.toString()));
    }

    private ResultActions reject(Long gymId, String reason) throws Exception {
        return mockMvc.perform(patch(REJECT, gymId).header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"%s\"}".formatted(reason)));
    }
}
