package com.pulseport.enquiry;

import com.pulseport.gym.Branch;
import com.pulseport.jobs.DailyJobStep;
import com.pulseport.notification.NotificationRepository;
import com.pulseport.notification.NotificationType;
import com.pulseport.platform.PlanFeature;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Round 2 #6 (D76): trial pass holders check in by QR on the trial days; staff are reminded once when it ends. */
class TrialPassIntegrationTest extends IntegrationTestSupport {

    @Autowired private EnquiryRepository enquiryRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private ApplicationContext context;

    private TenantFixture fx;
    private Branch branch1;
    private Branch branch2;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.ENQUIRIES);
        subscribeGym(fx.gymB().gym(), PlanFeature.ENQUIRIES);
        branch1 = enable(fx.gymA().branch1().branch());
        branch2 = enable(fx.gymA().branch2().branch());
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
    }

    private Branch enable(Branch b) {
        b.setAttendanceEnabled(true);
        return branchRepository.save(b);
    }

    private Enquiry trial(String phone, LocalDate start, LocalDate end) {
        return enquiryRepository.save(Enquiry.builder().gymId(branch1.getGymId()).branchId(branch1.getId()).name("Kiran Rao")
                .phone(phone).source(EnquirySource.WALK_IN).status(EnquiryStatus.TRIAL)
                .trialCode("T" + UUID.randomUUID().toString().replace("-", "").substring(0, 7).toUpperCase())
                .trialStart(start).trialEnd(end).createdAt(Instant.now()).updatedAt(Instant.now()).build());
    }

    private ResultActions checkIn(Branch branch, String code, String phone) throws Exception {
        return mockMvc.perform(post("/api/v1/public/check-in/{token}/trial", branch.getCheckinToken())
                .contentType(MediaType.APPLICATION_JSON).content("{\"trialCode\": \"%s\", \"phone\": \"%s\"}".formatted(code, phone)));
    }

    @Test
    @DisplayName("check-in on a trial day, once a day, own branch only, right phone only; staff see the visits")
    void checkIn() throws Exception {
        Enquiry e = trial("9876512345", today.minusDays(1), today.plusDays(1));
        checkIn(branch1, e.getTrialCode(), "9876500000").andExpect(status().isNotFound());
        checkIn(branch2, e.getTrialCode(), "9876512345").andExpect(status().isForbidden());
        checkIn(branch1, e.getTrialCode().toLowerCase(), "+91 98765 12345").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alreadyCheckedIn").value(false))
                .andExpect(jsonPath("$.data.guestName").value("Kiran Rao"))
                .andExpect(jsonPath("$.data.trialEnd").value(today.plusDays(1).toString()));
        checkIn(branch1, e.getTrialCode(), "9876512345").andExpect(jsonPath("$.data.alreadyCheckedIn").value(true));

        mockMvc.perform(get("/api/v1/manage/enquiries/{id}/trial-visits", e.getId())
                        .header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().admin()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].date").value(today.toString()));
        mockMvc.perform(get("/api/v1/manage/enquiries/{id}/trial-visits", e.getId())
                .header("Authorization", bearer(accessTokenFor(fx.gymB().owner())))).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("before or after the trial days: 422")
    void outsideTrial() throws Exception {
        Enquiry ended = trial("9876522345", today.minusDays(3), today.minusDays(1));
        checkIn(branch1, ended.getTrialCode(), "9876522345").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Your trial pass has ended. Ask at the desk about joining."));
        Enquiry later = trial("9876532345", today.plusDays(2), today.plusDays(4));
        checkIn(branch1, later.getTrialCode(), "9876532345").andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("the daily step asks branch staff to convert, once per trial")
    void reminder() {
        Enquiry ended = trial("9876542345", today.minusDays(3), today.minusDays(1));
        DailyJobStep step = context.getBeansOfType(DailyJobStep.class).values().stream()
                .filter(st -> st.name().equals("TRIAL_ENDED_REMINDERS")).findFirst().orElseThrow();
        step.run(today);
        step.run(today);
        Long adminId = fx.gymA().branch1().admin().getId();
        assertThat(notificationRepository.findAll()).filteredOn(n -> n.getUserId().equals(adminId)
                        && n.getType() == NotificationType.TRIAL_ENDED && n.getMessage().startsWith("Kiran Rao"))
                .hasSize(1)
                .allSatisfy(n -> assertThat(n.getMessage()).contains(ended.getTrialEnd().toString(), "0 visits"));
    }
}
