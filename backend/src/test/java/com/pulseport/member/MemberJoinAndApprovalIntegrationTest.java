package com.pulseport.member;

import com.jayway.jsonpath.JsonPath;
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
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M2.3: scan → register → approve → login, scopes, member limit, duplicates and unavailable branches. */
class MemberJoinAndApprovalIntegrationTest extends IntegrationTestSupport {

    private static final String JOIN = "/api/v1/public/join/{token}";
    private static final String APPROVALS = "/api/v1/manage/approvals";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private MembershipPlanRepository membershipPlanRepository;
    @Autowired private MemberMembershipRepository memberMembershipRepository;
    @Autowired private MemberProfileRepository memberProfileRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private Branch branch1;
    private MembershipPlan branch1Plan;
    private MembershipPlan allBranchesPlan;

    @BeforeEach
    void setUp() {
        clearInvocations(emailService);
        fx = createTenantFixture(); // 6 active members per gym
        approvedGym(fx.gymA().gym(), 50);
        approvedGym(fx.gymB().gym(), 50);
        branch1 = fx.gymA().branch1().branch();
        branch1Plan = plan(fx.gymA().gym(), branch1.getId(), "Monthly", 30);
        allBranchesPlan = plan(fx.gymA().gym(), null, "Quarterly All", 90);
    }

    private void approvedGym(Gym gym, Integer maxMembers) {
        gym.setGymCode("T" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase());
        gymRepository.save(gym);
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(5).maxMembers(maxMembers).build());
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(TODAY.minusDays(5)).endDate(TODAY.plusDays(25)).graceEndDate(TODAY.plusDays(32))
                .status(SubscriptionStatus.ACTIVE).amountPaid(new BigDecimal("999.00")).build());
    }

    private MembershipPlan plan(Gym gym, Long branchId, String name, int days) {
        return membershipPlanRepository.save(MembershipPlan.builder().gymId(gym.getId()).branchId(branchId)
                .accessType(branchId == null ? AccessType.ALL_BRANCHES : AccessType.SINGLE_BRANCH)
                .name(unique(name)).durationDays(days).price(new BigDecimal("1500.00")).build());
    }

    private ResultActions join(Branch branch, String email, Boolean consent) throws Exception {
        return mockMvc.perform(post(JOIN, branch.getMemberQrToken())
                .header("X-Forwarded-For", "198.18.%d.%d".formatted(UUID.randomUUID().hashCode() & 0xFF, UUID.randomUUID().hashCode() & 0xFF))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName": "Rahul Sharma", "email": "%s", "phone": "9876543210", "password": "%s",
                         "gender": "MALE", "dateOfBirth": "1995-04-12", "healthDataConsent": %s}
                        """.formatted(email, PASSWORD, consent)));
    }

    private Long joinAndGetId(Branch branch) throws Exception {
        String body = join(branch, unique("rahul") + "@example.com", true).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.memberId")).longValue();
    }

    private ResultActions approve(String token, Long memberId, Long planId, String extra) throws Exception {
        return mockMvc.perform(patch(APPROVALS + "/{id}/approve", memberId).header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"planId\": %d%s}".formatted(planId, extra == null ? "" : ", " + extra)));
    }

    @Test
    @DisplayName("full journey: join page, register with consent, pending login, approve, member code, membership, login")
    void fullJourney() throws Exception {
        mockMvc.perform(get(JOIN, branch1.getMemberQrToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.gymName").value(fx.gymA().gym().getName()))
                .andExpect(jsonPath("$.data.branchName").value(branch1.getName()))
                .andExpect(jsonPath("$.data.acceptingRegistrations").value(true));

        String email = unique("rahul") + "@example.com";
        String body = join(branch1, email, true)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        Long memberId = ((Number) JsonPath.read(body, "$.data.memberId")).longValue();
        MemberProfile profile = memberProfileRepository.findById(memberId).orElseThrow();
        assertThat(profile.getHealthDataConsent()).isTrue();
        assertThat(profile.getConsentAt()).isNotNull();
        assertThat(profile.getBranchId()).isEqualTo(branch1.getId());

        login(email, PASSWORD).andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("ACCOUNT_PENDING"));

        String admin = accessTokenFor(fx.gymA().branch1().admin());
        mockMvc.perform(get(APPROVALS).header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].email").value(email))
                .andExpect(jsonPath("$.data.items[0].gender").value("MALE"));

        String code = JsonPath.read(approve(admin, memberId, branch1Plan.getId(), "\"amount\": 1500, \"notes\": \"Cash\"")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.membership.startDate").value(TODAY.toString()))
                .andExpect(jsonPath("$.data.membership.endDate").value(TODAY.plusDays(29).toString()))
                .andExpect(jsonPath("$.data.membership.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString(), "$.data.memberCode");
        assertThat(code).matches(fx.gymA().gym().getGymCode() + "-M\\d{4}");

        List<MemberMembership> memberships = memberMembershipRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId);
        assertThat(memberships).hasSize(1);
        assertThat(memberships.get(0).getAmount()).isEqualByComparingTo("1500");
        // W3: the welcome email carries everything the welcome kit needs
        verify(emailService).sendMemberApproved(org.mockito.ArgumentMatchers.argThat(w -> w.email().equals(email)
                && w.memberCode().equals(code) && w.endDate().equals(TODAY.plusDays(29)) && w.startDate().equals(TODAY)
                && w.gymName().equals(fx.gymA().gym().getName())));
        List<AuditLog> approved = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("USER", memberId);
        assertThat(approved).extracting(AuditLog::getAction).containsExactly("MEMBER_APPROVED");
        assertThat(approved.get(0).getDetails()).containsEntry("planId", branch1Plan.getId().intValue());
        assertThat(String.valueOf(approved.get(0).getDetails().get("amount"))).startsWith("1500");

        login(email, PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.data.user.userCode").value(code));
        mockMvc.perform(get(APPROVALS).header("Authorization", bearer(admin))).andExpect(jsonPath("$.data.items", hasSize(0)));
        approve(admin, memberId, branch1Plan.getId(), null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    @DisplayName("owner sees approvals of every branch; a Branch Admin only their own; out-of-scope decisions are 404")
    void approvalScopes() throws Exception {
        Long inBranch1 = joinAndGetId(branch1);
        Long inBranch2 = joinAndGetId(fx.gymA().branch2().branch());
        Long inOtherGym = joinAndGetId(fx.gymB().branch1().branch());

        String owner = accessTokenFor(fx.gymA().owner());
        mockMvc.perform(get(APPROVALS).header("Authorization", bearer(owner)))
                .andExpect(jsonPath("$.data.items[*].id", org.hamcrest.Matchers.containsInAnyOrder(inBranch1.intValue(), inBranch2.intValue())));
        mockMvc.perform(get(APPROVALS).param("branchId", String.valueOf(fx.gymA().branch2().branch().getId()))
                        .header("Authorization", bearer(owner)))
                .andExpect(jsonPath("$.data.items", hasSize(1)));

        String admin1 = accessTokenFor(fx.gymA().branch1().admin());
        mockMvc.perform(get(APPROVALS).param("branchId", String.valueOf(fx.gymA().branch2().branch().getId()))
                        .header("Authorization", bearer(admin1)))
                .andExpect(jsonPath("$.data.items", hasSize(0)));
        approve(admin1, inBranch2, allBranchesPlan.getId(), null).andExpect(status().isNotFound());
        approve(owner, inOtherGym, allBranchesPlan.getId(), null).andExpect(status().isNotFound());
        mockMvc.perform(patch(APPROVALS + "/{id}/reject", inOtherGym).header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"Not ours\"}"))
                .andExpect(status().isNotFound());

        // The owner can approve any branch with a gym-wide plan
        approve(owner, inBranch2, allBranchesPlan.getId(), null).andExpect(status().isOk());
    }

    @Test
    @DisplayName("plan checks: another branch's plan, inactive plan, foreign plan and start date window")
    void planAndDateValidation() throws Exception {
        Long memberId = joinAndGetId(fx.gymA().branch2().branch());
        String owner = accessTokenFor(fx.gymA().owner());

        approve(owner, memberId, branch1Plan.getId(), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("planId"));
        MembershipPlan inactive = plan(fx.gymA().gym(), null, "Old", 30);
        inactive.setActive(false);
        membershipPlanRepository.save(inactive);
        approve(owner, memberId, inactive.getId(), null).andExpect(status().isBadRequest());
        MembershipPlan foreign = plan(fx.gymB().gym(), null, "Foreign", 30);
        approve(owner, memberId, foreign.getId(), null).andExpect(status().isBadRequest());
        approve(owner, memberId, allBranchesPlan.getId(), "\"startDate\": \"" + TODAY.minusDays(31) + "\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("startDate"));
        // D65: a refused plan changes nothing: the member stays PENDING, without a code or membership
        User stillPending = userRepository.findById(memberId).orElseThrow();
        assertThat(stillPending.getStatus()).isEqualTo("PENDING");
        assertThat(stillPending.getUserCode()).isNull();
        assertThat(memberMembershipRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId)).isEmpty();

        approve(owner, memberId, allBranchesPlan.getId(), "\"startDate\": \"" + TODAY.plusDays(10) + "\"")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.membership.endDate").value(TODAY.plusDays(99).toString()));
    }

    @Test
    @DisplayName("max_members counts the whole gym, also when a Branch Admin approves")
    void memberLimit() throws Exception {
        Gym gym = fx.gymA().gym();
        // A second, more recent period on a plan with max_members 7; the gym already has 6 active members
        approvedGym(gym, 7);
        GymSubscription latest = gymSubscriptionRepository.findByGymIdOrderByStartDateDescIdDesc(gym.getId()).get(0);
        latest.setStartDate(TODAY.minusDays(1));
        gymSubscriptionRepository.save(latest);

        Long first = joinAndGetId(branch1);
        Long second = joinAndGetId(branch1);
        String admin = accessTokenFor(fx.gymA().branch1().admin());
        approve(admin, first, branch1Plan.getId(), null).andExpect(status().isOk());
        approve(admin, second, branch1Plan.getId(), null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("PLAN_LIMIT_REACHED"));
        assertThat(userRepository.findById(second).orElseThrow().getStatus()).isEqualTo("PENDING");
    }

    @Test
    @DisplayName("reject stores the reason, emails the member and the member sees it at login")
    void reject() throws Exception {
        String email = unique("reject") + "@example.com";
        String body = join(branch1, email, true).andReturn().getResponse().getContentAsString();
        Long memberId = ((Number) JsonPath.read(body, "$.data.memberId")).longValue();

        mockMvc.perform(patch(APPROVALS + "/{id}/reject", memberId).header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().admin())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"Registered at the wrong branch\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.memberCode").doesNotExist());
        verify(emailService).sendMemberRejected(eq(email), any(), any(), eq("Registered at the wrong branch"));
        login(email, PASSWORD)
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_REJECTED"))
                .andExpect(jsonPath("$.message").value("Registered at the wrong branch"));

        mockMvc.perform(patch(APPROVALS + "/{id}/reject", memberId).header("Authorization", bearer(accessTokenFor(fx.gymA().owner())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("join rejects missing consent, duplicate email, unknown token, inactive branch and paused gym")
    void joinRejections() throws Exception {
        join(branch1, unique("c") + "@example.com", false)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("CONSENT_REQUIRED"));
        join(branch1, fx.gymA().owner().getEmail().toUpperCase(), true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE"));
        mockMvc.perform(get(JOIN, "f".repeat(64))).andExpect(status().isNotFound());

        Branch closed = fx.gymA().branch2().branch();
        closed.setStatus(BranchStatus.INACTIVE);
        branchRepository.save(closed);
        mockMvc.perform(get(JOIN, closed.getMemberQrToken()))
                .andExpect(jsonPath("$.data.acceptingRegistrations").value(false))
                .andExpect(jsonPath("$.data.unavailableReason").value("BRANCH_INACTIVE"));
        join(closed, unique("i") + "@example.com", true)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("BRANCH_INACTIVE"));

        Gym gymB = fx.gymB().gym();
        gymB.setStatus(GymStatus.ON_HOLD);
        gymRepository.save(gymB);
        mockMvc.perform(get(JOIN, fx.gymB().branch1().branch().getMemberQrToken()))
                .andExpect(jsonPath("$.data.unavailableReason").value("GYM_UNAVAILABLE"));
        join(fx.gymB().branch1().branch(), unique("h") + "@example.com", true)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("GYM_ON_HOLD"));

        mockMvc.perform(post(JOIN, branch1.getMemberQrToken()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"R\", \"email\": \"bad\", \"phone\": \"123\", \"password\": \"short\", \"dateOfBirth\": \"2999-01-01\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'healthDataConsent')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'dateOfBirth')]").exists());
        verify(emailService, never()).sendMemberApproved(any());
    }

    @Test
    @DisplayName("members and the Platform Admin cannot use approvals")
    void roles() throws Exception {
        Long memberId = joinAndGetId(branch1);
        for (User user : List.of(fx.gymA().branch1().members().get(0), createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))) {
            String token = accessTokenFor(user);
            mockMvc.perform(get(APPROVALS).header("Authorization", bearer(token))).andExpect(status().isForbidden());
            approve(token, memberId, allBranchesPlan.getId(), null).andExpect(status().isForbidden());
        }
    }
}
