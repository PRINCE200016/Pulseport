package com.pulseport.dashboard;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M4.3: branch and owner dashboard figures, scopes, and inactive gyms on the platform dashboard. */
class DashboardIntegrationTest extends IntegrationTestSupport {

    private static final String DASHBOARD = "/api/v1/manage/dashboard";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private MembershipPlanRepository membershipPlanRepository;
    @Autowired private MemberMembershipRepository memberMembershipRepository;
    @Autowired private DailyHealthLogRepository dailyRepository;

    private TenantFixture fx;
    private long expectedLapsed;

    @BeforeEach
    void setUp() {
        fx = createTenantFixture();
        Gym gym = fx.gymA().gym();
        MembershipPlan plan = membershipPlanRepository.save(MembershipPlan.builder().gymId(gym.getId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(BigDecimal.TEN).build());
        List<User> b1 = fx.gymA().branch1().members();
        membership(b1.get(0), plan, TODAY.minusDays(29), TODAY);             // due today
        membership(b1.get(1), plan, TODAY.minusDays(24), TODAY.plusDays(5)); // due this week
        if (TODAY.getDayOfMonth() > 1) {
            membership(b1.get(2), plan, TODAY.minusDays(30), TODAY.minusDays(1)); // lapsed this month
            expectedLapsed = 1;
        }
        b1.get(0).setApprovedAt(Instant.now());
        userRepository.save(b1.get(0));
        createUser(Role.MEMBER, gym.getId(), fx.gymA().branch1().branch().getId(), "PENDING", null);

        log(b1.get(0), TODAY);
        log(b1.get(1), TODAY);
        log(b1.get(1), TODAY.minusDays(1));
        log(fx.gymA().branch2().members().get(0), TODAY);
    }

    private void membership(User member, MembershipPlan plan, LocalDate start, LocalDate end) {
        memberMembershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(start).endDate(end).status(MembershipStatus.ACTIVE).build());
    }

    private void log(User member, LocalDate date) {
        dailyRepository.save(DailyHealthLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .logDate(date).steps(1000).build());
    }

    @Test
    @DisplayName("a Branch Admin sees their own branch, whatever branchId is passed")
    void branchAdmin() throws Exception {
        String admin1 = accessTokenFor(fx.gymA().branch1().admin());
        for (String branchParam : List.of("", String.valueOf(fx.gymA().branch2().branch().getId()))) {
            var request = get(DASHBOARD).header("Authorization", bearer(admin1));
            if (!branchParam.isEmpty()) {
                request = request.param("branchId", branchParam);
            }
            mockMvc.perform(request)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.branchId").value(fx.gymA().branch1().branch().getId()))
                    .andExpect(jsonPath("$.data.activeMembers").value(3))
                    .andExpect(jsonPath("$.data.pendingApprovals").value(1))
                    .andExpect(jsonPath("$.data.renewalsDueToday").value(1))
                    .andExpect(jsonPath("$.data.renewalsDueThisWeek").value(2))
                    .andExpect(jsonPath("$.data.expiredThisMonth").value(expectedLapsed))
                    .andExpect(jsonPath("$.data.newMembersThisMonth").value(1))
                    .andExpect(jsonPath("$.data.loggedToday").value(2))
                    .andExpect(jsonPath("$.data.activityTrend", hasSize(14)))
                    .andExpect(jsonPath("$.data.activityTrend[13].membersLogged").value(2))
                    .andExpect(jsonPath("$.data.activityTrend[12].membersLogged").value(1))
                    .andExpect(jsonPath("$.data.branches", hasSize(0)));
        }
    }

    @Test
    @DisplayName("the owner sees the whole gym with per-branch rows, or one branch of the gym")
    void owner() throws Exception {
        String owner = accessTokenFor(fx.gymA().owner());
        mockMvc.perform(get(DASHBOARD).header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branchId").doesNotExist())
                .andExpect(jsonPath("$.data.activeMembers").value(6))
                .andExpect(jsonPath("$.data.loggedToday").value(3))
                .andExpect(jsonPath("$.data.branches", hasSize(2)))
                .andExpect(jsonPath("$.data.branches[0].activeMembers").value(3))
                .andExpect(jsonPath("$.data.branches[0].pendingApprovals").value(1))
                .andExpect(jsonPath("$.data.branches[1].loggedToday").value(1));
        mockMvc.perform(get(DASHBOARD).param("branchId", String.valueOf(fx.gymA().branch2().branch().getId()))
                        .header("Authorization", bearer(owner)))
                .andExpect(jsonPath("$.data.activeMembers").value(3))
                .andExpect(jsonPath("$.data.loggedToday").value(1))
                .andExpect(jsonPath("$.data.renewalsDueThisWeek").value(0));
        mockMvc.perform(get(DASHBOARD).param("branchId", String.valueOf(fx.gymB().branch1().branch().getId()))
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isNotFound());
        for (User user : List.of(fx.gymA().branch1().members().get(0), createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))) {
            mockMvc.perform(get(DASHBOARD).header("Authorization", bearer(accessTokenFor(user)))).andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("platform dashboard counts gyms nobody has logged in to for 14 days")
    void inactiveGyms() throws Exception {
        String admin = accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null));
        Gym quiet = createGym(GymStatus.ACTIVE);
        User quietOwner = createUser(Role.GYM_OWNER, quiet.getId(), null, "ACTIVE", null);

        String before = mockMvc.perform(get("/api/v1/platform/dashboard").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long countBefore = ((Number) JsonPath.read(before, "$.data.inactiveGyms")).longValue();
        assertThat(countBefore).isPositive();
        assertThat((List<?>) JsonPath.read(before, "$.data.inactiveGymList")).hasSizeLessThanOrEqualTo(10);

        login(quietOwner.getEmail(), PASSWORD).andExpect(status().isOk());
        String after = mockMvc.perform(get("/api/v1/platform/dashboard").header("Authorization", bearer(admin)))
                .andReturn().getResponse().getContentAsString();
        assertThat(((Number) JsonPath.read(after, "$.data.inactiveGyms")).longValue()).isEqualTo(countBefore - 1);
    }
}
