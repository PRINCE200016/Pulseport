package com.pulseport.classes;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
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
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.6 classes: schedule, booking with capacity and waitlist, promotion on cancel, attendance, scope and feature. */
class ClassIntegrationTest extends IntegrationTestSupport {

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private GymClassRepository classRepository;
    @Autowired private ClassBookingRepository bookingRepository;

    private TenantFixture fx;
    private String owner;
    private LocalDate today;
    private LocalDate tomorrow;
    private User a;
    private User b;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.CLASSES);
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
        tomorrow = today.plusDays(1);
        a = fx.gymA().branch1().members().get(0);
        b = fx.gymA().branch1().members().get(1);
        cover(a);
        cover(b);
    }

    private void cover(User member) {
        MembershipPlan plan = planRepository.save(MembershipPlan.builder().gymId(member.getGymId()).accessType(AccessType.SINGLE_BRANCH)
                .branchId(member.getBranchId()).name(unique("Plan")).durationDays(30).price(BigDecimal.TEN).build());
        membershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .planId(plan.getId()).startDate(today.minusDays(5)).endDate(today.plusDays(25)).status(MembershipStatus.ACTIVE).build());
    }

    private long createClass(String token, Long branchId, LocalDate on, int capacity) throws Exception {
        String body = mockMvc.perform(post("/api/v1/manage/classes").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"branchId\": %s, \"name\": \"Zumba\", \"dayOfWeek\": %d, \"startTime\": \"18:30\", \"durationMinutes\": 60, \"capacity\": %d}"
                                .formatted(branchId, on.getDayOfWeek().getValue(), capacity)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    private ResultActions book(User member, long classId, LocalDate date) throws Exception {
        return mockMvc.perform(post("/api/v1/me/classes/{id}/book", classId).header("Authorization", bearer(accessTokenFor(member)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"date\": \"%s\"}".formatted(date)));
    }

    @Test
    @DisplayName("capacity 1: first member booked, second waitlisted; cancel promotes and notifies; schedules show counts")
    void bookWaitlistPromote() throws Exception {
        long c = createClass(owner, fx.gymA().branch1().branch().getId(), tomorrow, 1);
        String bookingA = book(a, c, tomorrow).andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("BOOKED"))
                .andReturn().getResponse().getContentAsString();
        book(b, c, tomorrow).andExpect(jsonPath("$.data.status").value("WAITLISTED"))
                .andExpect(jsonPath("$.data.waitlistPosition").value(1))
                .andExpect(jsonPath("$.message").value("Added to the waitlist"));
        book(a, c, tomorrow).andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/me/classes").header("Authorization", bearer(accessTokenFor(b))))
                .andExpect(jsonPath("$.data[?(@.classId == %d)].myStatus".formatted(c), hasItem("WAITLISTED")))
                .andExpect(jsonPath("$.data[?(@.classId == %d)].booked".formatted(c), hasItem(1)));
        mockMvc.perform(get("/api/v1/manage/classes/{id}/roster", c).param("date", tomorrow.toString()).header("Authorization", owner))
                .andExpect(jsonPath("$.data.bookings", hasSize(2)))
                .andExpect(jsonPath("$.data.occurrence.waitlisted").value(1));

        long idA = ((Number) JsonPath.read(bookingA, "$.data.id")).longValue();
        mockMvc.perform(post("/api/v1/me/class-bookings/{id}/cancel", idA).header("Authorization", bearer(accessTokenFor(a))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("CANCELLED"));
        mockMvc.perform(get("/api/v1/manage/classes/{id}/roster", c).param("date", tomorrow.toString()).header("Authorization", owner))
                .andExpect(jsonPath("$.data.bookings", hasSize(1)))
                .andExpect(jsonPath("$.data.bookings[0].memberId").value(b.getId()))
                .andExpect(jsonPath("$.data.bookings[0].status").value("BOOKED"));
        mockMvc.perform(get("/api/v1/notifications").header("Authorization", bearer(accessTokenFor(b))))
                .andExpect(jsonPath("$.data.items[*].type", hasItem("CLASS_SPOT_CONFIRMED")));
        // Someone else's booking is not found
        mockMvc.perform(post("/api/v1/me/class-bookings/{id}/cancel", idA).header("Authorization", bearer(accessTokenFor(b))))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("refusals: wrong weekday, beyond 7 days, no membership, another branch on a single-branch plan")
    void refusals() throws Exception {
        long c = createClass(owner, fx.gymA().branch1().branch().getId(), tomorrow, 10);
        book(a, c, today.plusDays(2)).andExpect(status().isBadRequest());
        book(a, c, tomorrow.plusDays(7)).andExpect(status().isBadRequest());
        book(fx.gymA().branch1().members().get(2), c, tomorrow).andExpect(status().isForbidden());
        long other = createClass(owner, fx.gymA().branch2().branch().getId(), tomorrow, 10);
        book(a, other, tomorrow).andExpect(status().isForbidden());
        subscribeGym(fx.gymB().gym(), PlanFeature.CLASSES);
        book(fx.gymB().branch1().members().get(0), c, tomorrow).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("attendance is marked only after the class started; branch admins stay in their branch; feature off is 403")
    void attendanceScopeFeature() throws Exception {
        long c = createClass(owner, fx.gymA().branch1().branch().getId(), tomorrow, 10);
        String booked = book(a, c, tomorrow).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(booked, "$.data.id")).longValue();
        mockMvc.perform(patch("/api/v1/manage/class-bookings/{id}", id).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"ATTENDED\"}"))
                .andExpect(status().isUnprocessableEntity());

        // A class yesterday at 06:00 has started: its booking can be marked
        GymClass past = classRepository.save(GymClass.builder().gymId(a.getGymId()).branchId(a.getBranchId()).name("Yoga")
                .dayOfWeek(today.minusDays(1).getDayOfWeek().getValue()).startTime(LocalTime.of(6, 0)).durationMinutes(60).capacity(5).build());
        ClassBooking pastBooking = bookingRepository.save(ClassBooking.builder().gymId(a.getGymId()).branchId(a.getBranchId())
                .classId(past.getId()).memberId(a.getId()).classDate(today.minusDays(1)).status(ClassBooking.Status.BOOKED).build());
        mockMvc.perform(patch("/api/v1/manage/class-bookings/{id}", pastBooking.getId())
                        .header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().admin())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"ATTENDED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ATTENDED"));
        mockMvc.perform(patch("/api/v1/manage/class-bookings/{id}", pastBooking.getId())
                        .header("Authorization", bearer(accessTokenFor(fx.gymA().branch2().admin())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"NO_SHOW\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/manage/classes").header("Authorization", bearer(accessTokenFor(fx.gymA().branch2().admin()))))
                .andExpect(jsonPath("$.data", hasSize(0)));

        subscribeGym(fx.gymA().gym(), PlanFeature.FREEZE);
        mockMvc.perform(get("/api/v1/me/classes").header("Authorization", bearer(accessTokenFor(a))))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
    }
}
