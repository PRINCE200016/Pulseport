package com.pulseport.memberreport;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.attendance.Attendance;
import com.pulseport.attendance.AttendanceRepository;
import com.pulseport.auth.User;
import com.pulseport.buddy.AiClient;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.health.BodyPart;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.health.LogSource;
import com.pulseport.health.WorkoutLog;
import com.pulseport.health.WorkoutLogRepository;
import com.pulseport.health.WorkoutTypeRepository;
import com.pulseport.notification.NotificationRepository;
import com.pulseport.notification.NotificationType;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** D97: the member reports job (AI once, rules fallback, idempotent, deferral), the member API, PDF links and emails. */
class MemberReportIntegrationTest extends IntegrationTestSupport {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final String AI_JSON = "{\"wentWell\": \"Great week, %s!\", \"mistakes\": \"Legs were skipped.\", "
            + "\"fixNext\": \"Train legs.\", \"actions\": [\"Squat on Monday\", \"Walk 15 minutes daily\", \"Sleep by 11\"]}";

    @MockBean private AiClient aiClient;
    @Autowired private MemberReportsStep step;
    @Autowired private MemberReportGenerator generator;
    @Autowired private MemberReportRepository reportRepository;
    @Autowired private AttendanceRepository attendanceRepository;
    @Autowired private WorkoutLogRepository workoutRepository;
    @Autowired private WorkoutTypeRepository workoutTypeRepository;
    @Autowired private DailyHealthLogRepository dailyRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;

    @DynamicPropertySource
    static void ai(DynamicPropertyRegistry registry) {
        registry.add("pulseport.ai.api-key", () -> "test-key");
    }

    private TenantFixture fx;
    private User english;
    private User hindi;
    private LocalDate monday;
    private LocalDate weekStart;

    @BeforeEach
    void setUp() throws Exception {
        reset(aiClient);
        fx = createTenantFixture();
        Gym gym = fx.gymA().gym();
        LocalDate today = LocalDate.now(IST);
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("AI plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(5)
                .aiBuddyEnabled(true).aiDailyLimitPerMember(5).build());
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(today.minusDays(60)).endDate(today.plusDays(30)).graceEndDate(today.plusDays(37))
                .status(SubscriptionStatus.ACTIVE).amountPaid(new BigDecimal("999.00")).build());

        monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        weekStart = monday.minusWeeks(1);
        english = fx.gymA().branch1().members().get(0);
        english.setFullName("Asha Verma");
        hindi = fx.gymA().branch1().members().get(1);
        hindi.setUiLanguage("hi");
        for (User u : List.of(english, hindi)) {
            u.setApprovedAt(Instant.now().minusSeconds(90L * 86400));
            userRepository.save(u);
        }
        mockMvc.perform(put("/api/v1/me/settings").header("Authorization", bearer(accessTokenFor(english)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"aiConsent\": true}")).andExpect(status().isOk());

        Instant visit = weekStart.atTime(7, 0).atZone(IST).toInstant();
        for (int d : new int[] {0, 1, 3}) {
            attendanceRepository.save(Attendance.builder().gymId(gym.getId()).branchId(english.getBranchId()).memberId(english.getId())
                    .checkInAt(visit.plusSeconds(d * 86400L)).checkOutAt(visit.plusSeconds(d * 86400L + 3600)).build());
        }
        Long type = workoutTypeRepository.findAll().get(0).getId();
        workoutRepository.save(WorkoutLog.builder().gymId(gym.getId()).branchId(english.getBranchId()).memberId(english.getId())
                .logDate(weekStart.plusDays(1)).workoutTypeId(type).durationMinutes((short) 50).caloriesBurned(300).effort((short) 4)
                .source(LogSource.MANUAL).bodyParts(new HashSet<>(List.of(BodyPart.CHEST, BodyPart.ARMS))).build());
        dailyRepository.save(DailyHealthLog.builder().gymId(gym.getId()).branchId(english.getBranchId()).memberId(english.getId())
                .logDate(weekStart.plusDays(1)).steps(9000).sleepMinutes(420).waterGlasses((short) 6).mood((short) 4)
                .createdAt(Instant.now()).build());
        dailyRepository.save(DailyHealthLog.builder().gymId(gym.getId()).branchId(hindi.getBranchId()).memberId(hindi.getId())
                .logDate(weekStart.plusDays(2)).steps(3000).createdAt(Instant.now()).build());
    }

    private MemberReport weekly(User member) {
        return reportRepository.findAll().stream().filter(r -> r.getMemberId().equals(member.getId()) && r.getPeriod() == ReportPeriod.WEEK
                && r.getPeriodStart().equals(weekStart)).findFirst().orElse(null);
    }

    @Test
    @DisplayName("Monday: AI writes the consenting member's report once from numbers only; others get rules text; reruns change nothing")
    void job() throws Exception {
        when(aiClient.generate(any())).thenReturn(new AiClient.AiReply(AI_JSON.formatted("Asha"), 200));
        when(emailService.sendMemberReportNow(anyString(), anyString(), anyString(), anyBoolean(), anyString(), anyString(), any()))
                .thenReturn(true);
        mockMvc.perform(put("/api/v1/me/reports/settings").header("Authorization", bearer(accessTokenFor(hindi)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"emailEnabled\": false}")).andExpect(status().isOk());

        step.run(monday);

        MemberReport en = weekly(english);
        assertThat(en.getSource()).isEqualTo(MemberReport.Source.AI);
        assertThat(en.getLanguage()).isEqualTo("en");
        assertThat(en.getContent()).contains("Great week, Asha!");
        assertThat(en.getStats()).contains("\"visitDays\":3").contains("\"longestVisitStreak\":2");
        assertThat(en.getEmailStatus()).isEqualTo(MemberReport.EmailStatus.SENT);
        ArgumentCaptor<AiClient.AiRequest> request = ArgumentCaptor.forClass(AiClient.AiRequest.class);
        verify(aiClient, atLeastOnce()).generate(request.capture());
        AiClient.AiRequest mine = request.getAllValues().stream().filter(r -> r.userMessage().contains("\"Asha\"")).findFirst().orElseThrow();
        assertThat(mine.json()).isTrue();
        assertThat(mine.userMessage()).doesNotContain("Verma").doesNotContain(english.getEmail());
        verify(emailService).sendMemberReportNow(eq(english.getEmail()), eq("Asha"), eq(fx.gymA().gym().getName()), eq(false),
                eq("en"), anyString(), any());

        MemberReport hi = weekly(hindi);
        assertThat(hi.getSource()).isEqualTo(MemberReport.Source.RULES);
        assertThat(hi.getLanguage()).isEqualTo("hi");
        assertThat(hi.getContent()).contains("स्टेप्स");
        assertThat(hi.getEmailStatus()).isEqualTo(MemberReport.EmailStatus.SKIPPED);
        assertThat(notificationRepository.findAll()).anyMatch(n -> n.getUserId().equals(english.getId())
                && n.getType() == NotificationType.REPORT_READY && ("REPORT:" + en.getId()).equals(n.getRefKey()));

        int calls = request.getAllValues().size();
        step.run(monday);
        verify(aiClient, times(calls)).generate(any());
        assertThat(reportRepository.findAll().stream().filter(r -> r.getMemberId().equals(english.getId())
                && r.getPeriod() == ReportPeriod.WEEK && r.getPeriodStart().equals(weekStart)).count()).isEqualTo(1);
    }

    @Test
    @DisplayName("an invalid AI answer keeps the rules text; no AI budget defers until the last catch-up day")
    void fallbackAndDeferral() {
        when(aiClient.generate(any())).thenReturn(new AiClient.AiReply("not json at all", 50));
        Gym gym = fx.gymA().gym();
        com.pulseport.security.TenantContext.set(fx.gymA().owner().getId(), com.pulseport.security.Role.GYM_OWNER, gym.getId(), null);
        try {
            assertThat(generator.make(english, gym, ReportPeriod.WEEK, weekStart, new MemberReportGenerator.AiBudget(0), false))
                    .isEqualTo(MemberReportGenerator.Outcome.DEFERRED);
            assertThat(weekly(english)).isNull();
            verify(aiClient, never()).generate(any());

            assertThat(generator.make(english, gym, ReportPeriod.WEEK, weekStart, new MemberReportGenerator.AiBudget(5), false))
                    .isEqualTo(MemberReportGenerator.Outcome.RULES);
            verify(aiClient, times(1)).generate(any());
            assertThat(weekly(english).getContent()).contains("actions");
            assertThat(generator.make(english, gym, ReportPeriod.WEEK, weekStart, new MemberReportGenerator.AiBudget(5), false))
                    .isEqualTo(MemberReportGenerator.Outcome.EXISTS);
            verify(aiClient, times(1)).generate(any());

            assertThat(generator.make(hindi, gym, ReportPeriod.MONTH, weekStart.withDayOfMonth(1), new MemberReportGenerator.AiBudget(0), true))
                    .isEqualTo(MemberReportGenerator.Outcome.RULES);
        } finally {
            com.pulseport.security.TenantContext.clear();
        }
    }

    @Test
    @DisplayName("member API: list, detail, PDF, signed link, settings; another member's report is 404")
    void api() throws Exception {
        when(aiClient.generate(any())).thenReturn(new AiClient.AiReply(AI_JSON.formatted("Asha"), 200));
        step.run(monday);
        String token = bearer(accessTokenFor(english));
        long id = weekly(english).getId();

        mockMvc.perform(get("/api/v1/me/reports").param("period", "WEEK").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].id").value(id))
                .andExpect(jsonPath("$.data.items[0].visitDays").value(3));
        mockMvc.perform(get("/api/v1/me/reports/{id}", id).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.actions.length()").value(3))
                .andExpect(jsonPath("$.data.stats.workouts.sessions").value(1))
                .andExpect(jsonPath("$.data.stats.workouts.avgEffort").value(4.0))
                .andExpect(jsonPath("$.data.stats.steps.goalDays").value(1));
        mockMvc.perform(get("/api/v1/me/reports/{id}", id).header("Authorization", bearer(accessTokenFor(hindi))))
                .andExpect(status().isNotFound());

        byte[] pdf = mockMvc.perform(get("/api/v1/me/reports/{id}/pdf", id).header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(doc)).contains("Your weekly report", "Great week, Asha!", "Squat on Monday");
        }
        String link = mockMvc.perform(post("/api/v1/me/reports/{id}/pdf-link", id).header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(link, "$.data.url");
        String path = url.substring(url.indexOf("/api/v1/public/reports/"));
        mockMvc.perform(get(path)).andExpect(status().isOk());
        mockMvc.perform(get(path.substring(0, path.length() - 2) + "xx")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/me/reports/{id}/pdf-link", id).header("Authorization", bearer(accessTokenFor(hindi))))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/me/reports/settings").header("Authorization", token))
                .andExpect(jsonPath("$.data.emailEnabled").value(true));
        mockMvc.perform(put("/api/v1/me/reports/settings").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest());
    }
}
