package com.pulseport.member;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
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
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Add-on: staff add a member manually (POST /manage/members). */
class MemberCreationIntegrationTest extends IntegrationTestSupport {

    private static final String MEMBERS = "/api/v1/manage/members";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private MembershipPlanRepository membershipPlanRepository;
    @Autowired private MemberMembershipRepository memberMembershipRepository;
    @Autowired private MemberProfileRepository memberProfileRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private SubscriptionPlan gymPlanA;
    private MembershipPlan monthly;
    private String owner;
    private String admin1;

    @BeforeEach
    void setUp() throws Exception {
        clearInvocations(emailService);
        fx = createTenantFixture();
        gymPlanA = approvedGym(fx.gymA().gym());
        approvedGym(fx.gymB().gym());
        monthly = membershipPlanRepository.save(MembershipPlan.builder().gymId(fx.gymA().gym().getId())
                .accessType(AccessType.ALL_BRANCHES).name(unique("Monthly")).durationDays(30).price(new BigDecimal("1500")).build());
        owner = accessTokenFor(fx.gymA().owner());
        admin1 = accessTokenFor(fx.gymA().branch1().admin());
    }

    private SubscriptionPlan approvedGym(Gym gym) {
        gym.setGymCode("T" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase());
        gymRepository.save(gym);
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(5).maxMembers(null).build());
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(TODAY.minusDays(1)).endDate(TODAY.plusDays(29)).graceEndDate(TODAY.plusDays(36))
                .status(SubscriptionStatus.ACTIVE).amountPaid(new BigDecimal("999.00")).build());
        return plan;
    }

    private static String email() {
        return UUID.randomUUID().toString().substring(0, 8) + "@add.example";
    }

    private static String phone() {
        return "9" + String.format("%09d", Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 1_000_000_000L));
    }

    private static String body(String email, String phone, Long branchId, String membership) {
        return """
                {"fullName": "Ravi Kumar", "phone": "%s", "email": "%s", "gender": "MALE", "dateOfBirth": "1992-03-04",
                 "branchId": %s, "membership": %s}
                """.formatted(phone, email, branchId, membership);
    }

    /** The first membership every staff add now needs (D65). */
    private String plan() {
        return "{\"planId\": %d}".formatted(monthly.getId());
    }

    private ResultActions create(String token, String json) throws Exception {
        return mockMvc.perform(post(MEMBERS).header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    @DisplayName("owner adds a member with a first membership: ACTIVE, code, no consent, membership, set-password email, audit")
    void ownerCreatesWithMembership() throws Exception {
        String email = email();
        Long branchId = fx.gymA().branch2().branch().getId();
        String json = body(email, phone(), branchId, "{\"planId\": %d, \"startDate\": \"%s\"}".formatted(monthly.getId(), TODAY));
        String response = create(owner, json)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.branchId").value(branchId))
                .andExpect(jsonPath("$.data.profile.healthDataConsent").value(false))
                .andExpect(jsonPath("$.data.currentMembership.planId").value(monthly.getId()))
                .andExpect(jsonPath("$.data.membershipState").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString();
        Long id = ((Number) JsonPath.read(response, "$.data.id")).longValue();
        String code = JsonPath.read(response, "$.data.memberCode");
        assertThat(code).startsWith(fx.gymA().gym().getGymCode());

        User member = userRepository.findById(id).orElseThrow();
        assertThat(member.getPasswordHash()).isEqualTo(MemberCreationService.NO_PASSWORD);
        assertThat(memberProfileRepository.findById(id).orElseThrow().getDateOfBirth()).isEqualTo(LocalDate.of(1992, 3, 4));
        List<MemberMembership> memberships = memberMembershipRepository.findAll().stream()
                .filter(m -> m.getMemberId().equals(id)).toList();
        assertThat(memberships).singleElement().satisfies(m -> {
            assertThat(m.getStartDate()).isEqualTo(TODAY);
            assertThat(m.getEndDate()).isEqualTo(TODAY.plusDays(29));
        });

        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendSetPasswordLink(eq(email), eq("Ravi Kumar"), eq(fx.gymA().gym().getName()), eq(code), link.capture());
        assertThat(link.getValue()).contains("/set-password?token=");

        List<AuditLog> audit = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("USER", id);
        assertThat(audit).extracting(AuditLog::getAction).containsExactly("MEMBER_CREATED");
        assertThat(audit.get(0).getGymId()).isEqualTo(fx.gymA().gym().getId());
        assertThat(audit.get(0).getDetails()).containsEntry("planId", monthly.getId().intValue()).containsKey("amount");

        // The member sets a password from the link and signs in
        String token = link.getValue().substring(link.getValue().indexOf("token=") + 6);
        mockMvc.perform(post("/api/v1/auth/set-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"password\":\"%s\"}".formatted(token, PASSWORD)))
                .andExpect(status().isOk());
        login(email, PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("D65: staff must choose a plan; without one it is a field error on membership and nothing is created")
    void planRequired() throws Exception {
        String email = email();
        create(owner, body(email, phone(), fx.gymA().branch1().branch().getId(), "null"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("membership"));
        create(owner, body(email, phone(), fx.gymA().branch1().branch().getId(), "{\"startDate\": \"" + TODAY + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("membership.planId"));
        assertThat(userRepository.existsByEmailIgnoreCase(email)).isFalse();
        verify(emailService, never()).sendSetPasswordLink(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("owner must choose a branch; another gym's branch is 404")
    void ownerBranchRules() throws Exception {
        create(owner, body(email(), phone(), null, plan()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("branchId"));
        create(owner, body(email(), phone(), fx.gymB().branch1().branch().getId(), plan()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("branch admin: own branch by default, another branch is 404")
    void branchAdminScope() throws Exception {
        create(admin1, body(email(), phone(), null, plan()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.branchId").value(fx.gymA().branch1().branch().getId()));
        create(admin1, body(email(), phone(), fx.gymA().branch2().branch().getId(), plan()))
                .andExpect(status().isNotFound());
        create(admin1, body(email(), phone(), fx.gymB().branch1().branch().getId(), plan()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("members and platform admins cannot add members")
    void roleMatrix() throws Exception {
        String member = accessTokenFor(fx.gymA().branch1().members().get(0));
        create(member, body(email(), phone(), fx.gymA().branch1().branch().getId(), plan())).andExpect(status().isForbidden());
        User platformAdmin = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);
        create(accessTokenFor(platformAdmin), body(email(), phone(), fx.gymA().branch1().branch().getId(), plan()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(MEMBERS).contentType(MediaType.APPLICATION_JSON)
                .content(body(email(), phone(), fx.gymA().branch1().branch().getId(), plan()))).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("duplicate email is DUPLICATE; a phone of this gym (any written form) is PHONE_IN_USE until confirmed (D68)")
    void duplicates() throws Exception {
        String email = email();
        String phone = phone();
        Long branch = fx.gymA().branch1().branch().getId();
        create(owner, body(email, phone, branch, plan())).andExpect(status().isCreated());
        User first = userRepository.findByEmailIgnoreCase(email).orElseThrow();

        create(owner, body(email.toUpperCase(), phone(), branch, plan()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        // "+91 98765-43210" is the same phone; the owner sees who has it
        String written = "+91 " + phone.substring(0, 5) + "-" + phone.substring(5);
        create(owner, body(email(), written, fx.gymA().branch2().branch().getId(), plan()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("PHONE_IN_USE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"))
                .andExpect(jsonPath("$.data.members[0].id").value(first.getId()))
                .andExpect(jsonPath("$.data.members[0].memberCode").value(first.getUserCode()))
                .andExpect(jsonPath("$.data.members[0].fullName").value("Ravi Kumar"))
                .andExpect(jsonPath("$.data.members[0].branchId").value(branch))
                .andExpect(jsonPath("$.data.inOtherBranch").value(false));
        // The Branch Admin of branch 2 only learns that another branch has it
        create(accessTokenFor(fx.gymA().branch2().admin()), body(email(), phone, null, plan()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("PHONE_IN_USE"))
                .andExpect(jsonPath("$.data.members").isEmpty())
                .andExpect(jsonPath("$.data.inOtherBranch").value(true));
        // Confirmed: added, stored in the canonical form
        String confirmedEmail = email();
        create(owner, body(confirmedEmail, written, fx.gymA().branch2().branch().getId(), plan())
                .replace("\"membership\"", "\"confirmDuplicatePhone\": true, \"membership\""))
                .andExpect(status().isCreated());
        assertThat(userRepository.findByEmailIgnoreCase(confirmedEmail).orElseThrow().getPhone()).isEqualTo(phone);
        // The same phone in another gym is fine, without a warning
        MembershipPlan gymBPlan = membershipPlanRepository.save(MembershipPlan.builder().gymId(fx.gymB().gym().getId())
                .accessType(AccessType.ALL_BRANCHES).name(unique("Monthly")).durationDays(30).price(new BigDecimal("1200")).build());
        create(accessTokenFor(fx.gymB().owner()), body(email(), phone, fx.gymB().branch1().branch().getId(),
                "{\"planId\": %d}".formatted(gymBPlan.getId())))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("member limit of the gym's plan: PLAN_LIMIT_REACHED and nothing is created")
    void memberLimit() throws Exception {
        long active = userRepository.countActiveMembersOfGym(fx.gymA().gym().getId());
        gymPlanA.setMaxMembers((int) active);
        subscriptionPlanRepository.save(gymPlanA);
        String email = email();
        create(owner, body(email, phone(), fx.gymA().branch1().branch().getId(), plan()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("PLAN_LIMIT_REACHED"));
        assertThat(userRepository.existsByEmailIgnoreCase(email)).isFalse();
        verify(emailService, never()).sendSetPasswordLink(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("an invalid first membership rolls the member back")
    void invalidMembershipRollsBack() throws Exception {
        String email = email();
        create(owner, body(email, phone(), fx.gymA().branch1().branch().getId(),
                "{\"planId\": %d, \"startDate\": \"%s\"}".formatted(monthly.getId(), TODAY.minusDays(60))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("startDate"));
        assertThat(userRepository.existsByEmailIgnoreCase(email)).isFalse();
    }

    @Test
    @DisplayName("bean validation on the body")
    void validation() throws Exception {
        create(owner, body("not-an-email", "12345", fx.gymA().branch1().branch().getId(), plan()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }
}
