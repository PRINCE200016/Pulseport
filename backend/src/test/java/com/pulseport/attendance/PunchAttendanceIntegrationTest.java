package com.pulseport.attendance;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.jobs.AutoCheckOutStep;
import com.pulseport.jobs.StepResult;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipFreeze;
import com.pulseport.membership.MembershipFreezeRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.platform.PlanFeature;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.13 (D60): member punch in/out, the 180-minute open-visit rule, staff KPIs and the auto check-out step. */
class PunchAttendanceIntegrationTest extends IntegrationTestSupport {

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private MembershipFreezeRepository freezeRepository;
    @Autowired private AttendanceRepository attendanceRepository;
    @Autowired private AutoCheckOutStep autoCheckOutStep;

    private TenantFixture fx;
    private Branch branch1;
    private LocalDate today;
    private ZoneId zone;

    @BeforeEach
    void setUp() {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.SELF_CHECK_IN);
        subscribeGym(fx.gymB().gym());
        branch1 = enable(fx.gymA().branch1().branch());
        enable(fx.gymA().branch2().branch());
        zone = ZoneId.of(fx.gymA().gym().getTimezone());
        today = LocalDate.now(zone);
    }

    private Branch enable(Branch branch) {
        branch.setAttendanceEnabled(true);
        return branchRepository.save(branch);
    }

    private MemberMembership cover(User member) {
        MembershipPlan plan = planRepository.save(MembershipPlan.builder().gymId(member.getGymId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Plan")).durationDays(30).price(BigDecimal.TEN).build());
        return membershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(today.minusDays(5)).endDate(today.plusDays(25))
                .status(MembershipStatus.ACTIVE).build());
    }

    private User phone(User member, String phone) {
        member.setPhone(phone);
        return userRepository.save(member);
    }

    private Attendance visit(User member, Instant checkIn, Instant checkOut) {
        return attendanceRepository.save(Attendance.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).checkInAt(checkIn).checkOutAt(checkOut).build());
    }

    private ResultActions call(User user, String method, String path) throws Exception {
        var request = "POST".equals(method) ? post(path) : get(path);
        return mockMvc.perform(request.header("Authorization", bearer(accessTokenFor(user))).contentType(MediaType.APPLICATION_JSON));
    }

    @Test
    @DisplayName("punch in, refuse a second punch-in while open, QR scan returns the open visit, punch out, punch in again the same day")
    void punchInAndOut() throws Exception {
        User member = phone(fx.gymA().branch1().members().get(0), "9876500101");
        cover(member);

        call(member, "GET", "/api/v1/me/attendance/current").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.visit").doesNotExist())
                .andExpect(jsonPath("$.data.punchInAllowed").value(true))
                .andExpect(jsonPath("$.data.reason").doesNotExist())
                .andExpect(jsonPath("$.data.autoOutMinutes").value(180));

        String body = call(member, "POST", "/api/v1/me/attendance/punch-in").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.method").value("APP"))
                .andExpect(jsonPath("$.data.branchId").value(branch1.getId()))
                .andExpect(jsonPath("$.data.memberPhone").doesNotExist())
                .andExpect(jsonPath("$.data.checkOutAt").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long visitId = ((Number) JsonPath.read(body, "$.data.id")).longValue();

        call(member, "GET", "/api/v1/me/attendance/current")
                .andExpect(jsonPath("$.data.visit.id").value(visitId))
                .andExpect(jsonPath("$.data.punchInAllowed").value(false));
        call(member, "POST", "/api/v1/me/attendance/punch-in").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));
        // The QR scan follows the same rule: the open visit comes back
        mockMvc.perform(post("/api/v1/me/check-in").header("Authorization", bearer(accessTokenFor(member)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"token\": \"%s\"}".formatted(branch1.getCheckinToken())))
                .andExpect(jsonPath("$.data.alreadyCheckedIn").value(true));

        call(member, "POST", "/api/v1/me/attendance/punch-out").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(visitId))
                .andExpect(jsonPath("$.data.checkOutAt").exists());
        call(member, "POST", "/api/v1/me/attendance/punch-out").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));

        // Several visits a day
        call(member, "POST", "/api/v1/me/attendance/punch-in").andExpect(status().isCreated());
        assertThat(attendanceRepository.findAll()).filteredOn(a -> a.getMemberId().equals(member.getId())).hasSize(2);
    }

    @Test
    @DisplayName("a visit older than 180 minutes is no longer open: punch-in allowed, not inside; the job closes it at +180, once")
    void staleVisitsAndAutoCheckOut() throws Exception {
        User member = phone(fx.gymA().branch1().members().get(0), "9876500102");
        cover(member);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Attendance stale = visit(member, now.minus(Duration.ofMinutes(190)), null);
        User other = fx.gymA().branch1().members().get(1);
        cover(other);
        Attendance fresh = visit(other, now.minus(Duration.ofMinutes(170)), null);

        call(member, "GET", "/api/v1/me/attendance/current")
                .andExpect(jsonPath("$.data.visit").doesNotExist())
                .andExpect(jsonPath("$.data.punchInAllowed").value(true));
        call(fx.gymA().owner(), "GET", "/api/v1/manage/attendance/inside")
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(fresh.getId()));
        call(other, "POST", "/api/v1/me/attendance/punch-in").andExpect(status().isUnprocessableEntity());

        StepResult first = autoCheckOutStep.run(today);
        assertThat(first.succeeded()).isTrue();
        assertThat(first.changed()).isGreaterThanOrEqualTo(1);
        assertThat(attendanceRepository.findById(stale.getId()).orElseThrow().getCheckOutAt())
                .isEqualTo(stale.getCheckInAt().plus(Duration.ofMinutes(180)));
        assertThat(attendanceRepository.findById(fresh.getId()).orElseThrow().getCheckOutAt()).isNull();
        Instant closedAt = attendanceRepository.findById(stale.getId()).orElseThrow().getCheckOutAt();
        autoCheckOutStep.run(today);
        assertThat(attendanceRepository.findById(stale.getId()).orElseThrow().getCheckOutAt()).as("idempotent").isEqualTo(closedAt);
    }

    @Test
    @DisplayName("refusals and reasons: feature off, attendance off, no membership, frozen; staff and other roles cannot punch")
    void reasonsAndRoles() throws Exception {
        User noMembership = fx.gymA().branch1().members().get(0);
        call(noMembership, "GET", "/api/v1/me/attendance/current").andExpect(jsonPath("$.data.reason").value("NO_MEMBERSHIP"))
                .andExpect(jsonPath("$.data.punchInAllowed").value(false));
        call(noMembership, "POST", "/api/v1/me/attendance/punch-in").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        User frozen = fx.gymA().branch1().members().get(1);
        MemberMembership m = cover(frozen);
        freezeRepository.save(MembershipFreeze.builder().gymId(frozen.getGymId()).branchId(frozen.getBranchId()).memberId(frozen.getId())
                .membershipId(m.getId()).startDate(today.minusDays(1)).endDate(today.plusDays(10)).days(12).reason("Travel").build());
        call(frozen, "GET", "/api/v1/me/attendance/current").andExpect(jsonPath("$.data.reason").value("FROZEN"));
        call(frozen, "POST", "/api/v1/me/attendance/punch-in").andExpect(status().isUnprocessableEntity());

        User offBranch = fx.gymA().branch2().members().get(0);
        cover(offBranch);
        Branch branch2 = fx.gymA().branch2().branch();
        branch2.setAttendanceEnabled(false);
        branchRepository.save(branch2);
        call(offBranch, "GET", "/api/v1/me/attendance/current").andExpect(jsonPath("$.data.reason").value("ATTENDANCE_OFF"));
        call(offBranch, "POST", "/api/v1/me/attendance/punch-in").andExpect(status().isForbidden());

        User gymB = fx.gymB().branch1().members().get(0);
        cover(gymB);
        call(gymB, "GET", "/api/v1/me/attendance/current").andExpect(jsonPath("$.data.reason").value("FEATURE_OFF"));
        call(gymB, "POST", "/api/v1/me/attendance/punch-in").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));

        call(fx.gymA().owner(), "POST", "/api/v1/me/attendance/punch-in").andExpect(status().isForbidden());
        call(fx.gymA().branch1().admin(), "GET", "/api/v1/me/attendance/current").andExpect(status().isForbidden());
        call(noMembership, "GET", "/api/v1/manage/attendance/summary").andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("summary, inside and not-coming: counts, phone for staff, branch scope, foreign branch 404, days validation")
    void staffKpis() throws Exception {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        User inside = phone(fx.gymA().branch1().members().get(0), "9876500111");
        cover(inside);
        visit(inside, now.minus(Duration.ofMinutes(2)), null);
        User cameAndLeft = fx.gymA().branch1().members().get(1);
        cover(cameAndLeft);
        visit(cameAndLeft, now.minus(Duration.ofMinutes(3)), now.minus(Duration.ofMinutes(1)));
        visit(cameAndLeft, today.minusDays(3).atStartOfDay(zone).toInstant().plus(Duration.ofHours(9)), null);
        User threeDaysAgo = fx.gymA().branch1().members().get(2);
        cover(threeDaysAgo);
        visit(threeDaysAgo, today.minusDays(3).atStartOfDay(zone).toInstant().plus(Duration.ofHours(9)),
                today.minusDays(3).atStartOfDay(zone).toInstant().plus(Duration.ofHours(10)));
        User never = fx.gymA().branch2().members().get(0);
        cover(never);
        User lapsed = fx.gymA().branch2().members().get(1);
        cover(lapsed);
        visit(lapsed, today.minusDays(20).atStartOfDay(zone).toInstant().plus(Duration.ofHours(9)), null);
        // A member without a membership is not counted anywhere
        visit(fx.gymA().branch2().members().get(2), today.minusDays(30).atStartOfDay(zone).toInstant(), null);

        call(fx.gymA().owner(), "GET", "/api/v1/manage/attendance/summary").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.date").value(today.toString()))
                .andExpect(jsonPath("$.data.activeMembers").value(5))
                .andExpect(jsonPath("$.data.cameToday").value(2))
                .andExpect(jsonPath("$.data.insideNow").value(1))
                .andExpect(jsonPath("$.data.notYetToday").value(3))
                .andExpect(jsonPath("$.data.notComing7Days").value(2));
        call(fx.gymA().branch1().admin(), "GET", "/api/v1/manage/attendance/summary")
                .andExpect(jsonPath("$.data.activeMembers").value(3))
                .andExpect(jsonPath("$.data.notComing7Days").value(0));
        call(fx.gymA().owner(), "GET", "/api/v1/manage/attendance/summary?branchId=" + fx.gymA().branch2().branch().getId())
                .andExpect(jsonPath("$.data.activeMembers").value(2))
                .andExpect(jsonPath("$.data.cameToday").value(0));

        call(fx.gymA().branch1().admin(), "GET", "/api/v1/manage/attendance/inside")
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].memberId").value(inside.getId()))
                .andExpect(jsonPath("$.data[0].memberPhone").value("9876500111"));

        call(fx.gymA().owner(), "GET", "/api/v1/manage/attendance/not-coming")
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].memberId").value(never.getId()))
                .andExpect(jsonPath("$.data[0].lastVisit").doesNotExist())
                .andExpect(jsonPath("$.data[0].daysSince").doesNotExist())
                .andExpect(jsonPath("$.data[1].memberId").value(lapsed.getId()))
                .andExpect(jsonPath("$.data[1].lastVisit").value(today.minusDays(20).toString()))
                .andExpect(jsonPath("$.data[1].daysSince").value(20))
                .andExpect(jsonPath("$.data[1].branchName").value(fx.gymA().branch2().branch().getName()));
        call(fx.gymA().owner(), "GET", "/api/v1/manage/attendance/not-coming?days=2")
                .andExpect(jsonPath("$.data", hasSize(3)));
        call(fx.gymA().owner(), "GET", "/api/v1/manage/attendance/not-coming?days=0")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("days"));

        // Scope: a Branch Admin naming another branch, or an owner naming another gym's branch, is 404
        String b2 = "?branchId=" + fx.gymA().branch2().branch().getId();
        call(fx.gymA().branch1().admin(), "GET", "/api/v1/manage/attendance/summary" + b2).andExpect(status().isNotFound());
        call(fx.gymA().branch1().admin(), "GET", "/api/v1/manage/attendance/inside" + b2).andExpect(status().isNotFound());
        call(fx.gymA().branch1().admin(), "GET", "/api/v1/manage/attendance/not-coming" + b2).andExpect(status().isNotFound());
        call(fx.gymB().owner(), "GET", "/api/v1/manage/attendance/summary" + b2).andExpect(status().isNotFound());
        // Gym B sees none of gym A's visits
        call(fx.gymB().owner(), "GET", "/api/v1/manage/attendance/inside").andExpect(jsonPath("$.data", hasSize(0)));
        call(fx.gymB().owner(), "GET", "/api/v1/manage/attendance/summary")
                .andExpect(jsonPath("$.data.activeMembers").value(0))
                .andExpect(jsonPath("$.data.cameToday").value(0));
    }
}
