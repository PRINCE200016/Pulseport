package com.pulseport.membership;

import com.pulseport.auth.User;
import com.pulseport.classes.ClassBooking;
import com.pulseport.classes.ClassBookingRepository;
import com.pulseport.classes.GymClass;
import com.pulseport.classes.GymClassRepository;
import com.pulseport.notification.NotificationRepository;
import com.pulseport.platform.PlanFeature;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import com.pulseport.training.MemberPtPackage;
import com.pulseport.training.MemberPtPackageRepository;
import com.pulseport.training.PtPackage;
import com.pulseport.training.PtPackageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Round 1 #5 (D67): what a freeze does to class bookings and PT packages, and what an early unfreeze gives back. */
class FreezeEffectsIntegrationTest extends IntegrationTestSupport {

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private GymClassRepository classRepository;
    @Autowired private ClassBookingRepository bookingRepository;
    @Autowired private PtPackageRepository ptPackageRepository;
    @Autowired private MemberPtPackageRepository memberPackageRepository;
    @Autowired private NotificationRepository notificationRepository;

    private TenantFixture fx;
    private LocalDate today;
    private User member;
    private String admin1;
    private PtPackage ptPackage;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.FREEZE, PlanFeature.CLASSES, PlanFeature.PERSONAL_TRAINING);
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
        member = fx.gymA().branch1().members().get(0);
        MembershipPlan plan = planRepository.save(MembershipPlan.builder().gymId(member.getGymId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(60).price(new BigDecimal("1500")).build());
        membershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(today.minusDays(5)).endDate(today.plusDays(54))
                .status(MembershipStatus.ACTIVE).build());
        admin1 = bearer(accessTokenFor(fx.gymA().branch1().admin()));
        ptPackage = ptPackageRepository.save(PtPackage.builder().gymId(member.getGymId()).name(unique("PT")).sessions(10)
                .validityDays(60).price(new BigDecimal("5000")).build());
    }

    /** A class at branch 2: the Branch Admin of branch 1 freezes, the member booked at the other branch. */
    private GymClass otherBranchClass(int capacity) {
        return classRepository.save(GymClass.builder().gymId(member.getGymId()).branchId(fx.gymA().branch2().branch().getId())
                .name(unique("Yoga")).dayOfWeek(1).startTime(LocalTime.of(7, 0)).durationMinutes(60).capacity(capacity).build());
    }

    private ClassBooking book(User who, GymClass c, LocalDate date, ClassBooking.Status status, int secondsAgo) {
        return bookingRepository.save(ClassBooking.builder().gymId(c.getGymId()).branchId(c.getBranchId()).classId(c.getId())
                .memberId(who.getId()).classDate(date).status(status).createdAt(Instant.now().minusSeconds(secondsAgo)).build());
    }

    private MemberPtPackage pt(LocalDate start, LocalDate end, MemberPtPackage.Status status) {
        return memberPackageRepository.save(MemberPtPackage.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).packageId(ptPackage.getId()).packageName(ptPackage.getName()).sessionsTotal(10)
                .startDate(start).endDate(end).status(status).build());
    }

    private void freeze(String body) throws Exception {
        mockMvc.perform(post("/api/v1/manage/members/{id}/freeze", member.getId()).header("Authorization", admin1)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("bookings inside the freeze are cancelled (any branch), the waitlist moves up, the member is told; PT packages move")
    void freezeCancelsBookingsAndMovesPackages() throws Exception {
        GymClass full = otherBranchClass(1);
        GymClass other = otherBranchClass(5);
        User waiting = fx.gymA().branch2().members().get(0);
        ClassBooking inside = book(member, full, today.plusDays(3), ClassBooking.Status.BOOKED, 60);
        ClassBooking queued = book(waiting, full, today.plusDays(3), ClassBooking.Status.WAITLISTED, 30);
        ClassBooking waitlistedInside = book(member, other, today.plusDays(5), ClassBooking.Status.WAITLISTED, 10);
        ClassBooking after = book(member, other, today.plusDays(15), ClassBooking.Status.BOOKED, 10);

        MemberPtPackage running = pt(today.minusDays(10), today.plusDays(20), MemberPtPackage.Status.ACTIVE);
        MemberPtPackage future = pt(today.plusDays(5), today.plusDays(35), MemberPtPackage.Status.ACTIVE);
        MemberPtPackage ended = pt(today.minusDays(40), today.minusDays(1), MemberPtPackage.Status.ACTIVE);
        MemberPtPackage completed = pt(today.minusDays(10), today.plusDays(20), MemberPtPackage.Status.COMPLETED);

        // Frozen from tomorrow for 10 days: today+1 .. today+10
        freeze("{\"startDate\": \"%s\", \"days\": 10, \"reason\": \"Travel\"}".formatted(today.plusDays(1)));

        assertThat(bookingRepository.findById(inside.getId()).orElseThrow().getStatus()).isEqualTo(ClassBooking.Status.CANCELLED);
        assertThat(bookingRepository.findById(queued.getId()).orElseThrow().getStatus()).as("promoted").isEqualTo(ClassBooking.Status.BOOKED);
        assertThat(bookingRepository.findById(waitlistedInside.getId()).orElseThrow().getStatus()).isEqualTo(ClassBooking.Status.CANCELLED);
        assertThat(bookingRepository.findById(after.getId()).orElseThrow().getStatus()).as("after the freeze").isEqualTo(ClassBooking.Status.BOOKED);
        assertThat(notificationRepository.findAll()).filteredOn(n -> n.getUserId().equals(member.getId()))
                .anySatisfy(n -> {
                    assertThat(n.getType().name()).isEqualTo("CLASS_BOOKING_CANCELLED");
                    assertThat(n.getMessage()).contains("2 class bookings");
                });

        assertThat(memberPackageRepository.findById(running.getId()).orElseThrow())
                .satisfies(p -> {
                    assertThat(p.getStartDate()).isEqualTo(today.minusDays(10));
                    assertThat(p.getEndDate()).isEqualTo(today.plusDays(30));
                });
        assertThat(memberPackageRepository.findById(future.getId()).orElseThrow())
                .satisfies(p -> {
                    assertThat(p.getStartDate()).isEqualTo(today.plusDays(15));
                    assertThat(p.getEndDate()).isEqualTo(today.plusDays(45));
                });
        assertThat(memberPackageRepository.findById(ended.getId()).orElseThrow().getEndDate()).isEqualTo(today.minusDays(1));
        assertThat(memberPackageRepository.findById(completed.getId()).orElseThrow().getEndDate()).isEqualTo(today.plusDays(20));

        // Cancelled before it started: all 10 days come back, the packages are where they were
        mockMvc.perform(post("/api/v1/manage/members/{id}/unfreeze", member.getId()).header("Authorization", admin1))
                .andExpect(status().isOk());
        assertThat(memberPackageRepository.findById(running.getId()).orElseThrow().getEndDate()).isEqualTo(today.plusDays(20));
        assertThat(memberPackageRepository.findById(future.getId()).orElseThrow())
                .satisfies(p -> {
                    assertThat(p.getStartDate()).isEqualTo(today.plusDays(5));
                    assertThat(p.getEndDate()).isEqualTo(today.plusDays(35));
                });
    }

    @Test
    @DisplayName("an early unfreeze gives back only the unused days; no PT session can be logged on a frozen day")
    void earlyUnfreezeAndPtSessions() throws Exception {
        MemberPtPackage running = pt(today.minusDays(10), today.plusDays(20), MemberPtPackage.Status.ACTIVE);
        freeze("{\"days\": 10, \"reason\": \"Injury\"}");
        assertThat(memberPackageRepository.findById(running.getId()).orElseThrow().getEndDate()).isEqualTo(today.plusDays(30));

        mockMvc.perform(post("/api/v1/manage/member-pt-packages/{id}/sessions", running.getId()).header("Authorization", admin1)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("The membership is frozen on that date"));

        // Ended today: today counts as unfrozen, 10 days given back, the package ends where it did
        mockMvc.perform(post("/api/v1/manage/members/{id}/unfreeze", member.getId()).header("Authorization", admin1))
                .andExpect(status().isOk());
        assertThat(memberPackageRepository.findById(running.getId()).orElseThrow().getEndDate()).isEqualTo(today.plusDays(20));
        mockMvc.perform(post("/api/v1/manage/member-pt-packages/{id}/sessions", running.getId()).header("Authorization", admin1)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isOk());
    }
}
