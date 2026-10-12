package com.pulseport.buddy;

import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.health.WorkoutType;
import com.pulseport.health.WorkoutTypeRepository;
import com.pulseport.member.BuddyLanguage;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M5.3: Pulse Buddy chat, limits, fallbacks, privacy, history, tenant isolation and the weekly recap. The AI is always a mock. */
class BuddyIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private static final String TEXT_REPLY = "{\"type\":\"TEXT\",\"reply\":\"Waah! Keep going, champ!\",\"proposal\":null}";

    @MockBean private AiClient aiClient;
    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private WorkoutTypeRepository workoutTypeRepository;
    @Autowired private DailyHealthLogRepository dailyHealthLogRepository;
    @Autowired private AiMessageRepository messageRepository;
    @Autowired private BuddyTemplateEngine templateEngine;
    @Autowired private AiWeeklyRecapRepository recapRepository;
    @Autowired private AiProperties aiProperties;
    @Autowired private JdbcTemplate jdbc;

    private TenantFixture fx;
    private User member;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribe(fx.gymA().gym(), true, 20);
        member = fx.gymA().branch1().members().get(0);
        member.setPhone("98765" + String.format("%05d", Math.abs(UUID.randomUUID().hashCode()) % 100000));
        member.setUserCode("MB" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase());
        member = userRepository.save(member);
        token = accessTokenFor(member);
        aiConsent(token, true);
    }

    private void subscribe(Gym gym, boolean aiEnabled, int dailyLimit) {
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(5)
                .aiBuddyEnabled(aiEnabled).aiDailyLimitPerMember(dailyLimit).build());
        gymSubscriptionRepository.findByGymIdOrderByStartDateDescIdDesc(gym.getId()).forEach(s -> {
            s.setStatus(SubscriptionStatus.CANCELLED);
            gymSubscriptionRepository.save(s);
        });
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(TODAY.minusDays(5)).endDate(TODAY.plusDays(25)).graceEndDate(TODAY.plusDays(32))
                .status(SubscriptionStatus.ACTIVE).amountPaid(new BigDecimal("999.00")).build());
    }

    private void aiConsent(String t, boolean on) throws Exception {
        mockMvc.perform(put("/api/v1/me/settings").header("Authorization", bearer(t))
                .contentType(MediaType.APPLICATION_JSON).content("{\"aiConsent\":" + on + "}")).andExpect(status().isOk());
    }

    private ResultActions chat(String t, String message) throws Exception {
        return mockMvc.perform(post("/api/v1/me/buddy/chat").header("Authorization", bearer(t))
                .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"" + message + "\"}"));
    }

    private ResultActions get_(String t, String url) throws Exception {
        return mockMvc.perform(get(url).header("Authorization", bearer(t)));
    }

    private void aiReplies(String text) {
        doReturn(new AiClient.AiReply(text, 50)).when(aiClient).generate(any());
    }

    private AiClient.AiRequest lastRequest(int calls) {
        ArgumentCaptor<AiClient.AiRequest> captor = ArgumentCaptor.forClass(AiClient.AiRequest.class);
        verify(aiClient, times(calls)).generate(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("a TEXT reply is returned, both messages are stored and one message of the allowance is used")
    void textReply() throws Exception {
        aiReplies(TEXT_REPLY);

        chat(token, "yaar aaj mann nahi kar raha").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("TEXT"))
                .andExpect(jsonPath("$.data.reply").value("Waah! Keep going, champ!"))
                .andExpect(jsonPath("$.data.proposal").doesNotExist())
                .andExpect(jsonPath("$.data.fallback").value(false))
                .andExpect(jsonPath("$.data.remainingToday").value(19));

        get_(token, "/api/v1/me/buddy/messages").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(2))
                .andExpect(jsonPath("$.data.items[0].sender").value("BUDDY"))
                .andExpect(jsonPath("$.data.items[1].sender").value("MEMBER"))
                .andExpect(jsonPath("$.data.items[1].content").value("yaar aaj mann nahi kar raha"));
        get_(token, "/api/v1/me/buddy/usage").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.used").value(1))
                .andExpect(jsonPath("$.data.limit").value(20))
                .andExpect(jsonPath("$.data.remaining").value(19))
                .andExpect(jsonPath("$.data.planEnabled").value(true))
                .andExpect(jsonPath("$.data.consentGiven").value(true));
        assertThat(jdbc.queryForObject("SELECT tokens_used FROM ai_usage_daily WHERE member_id = ?", Integer.class, member.getId()))
                .isEqualTo(50);
    }

    @Test
    @DisplayName("the prompt holds anonymised context only: no name, phone, email or member code of anyone")
    void noPiiInThePrompt() throws Exception {
        aiReplies(TEXT_REPLY);
        chat(token, "kal kitne steps kiye the?").andExpect(status().isOk());

        AiClient.AiRequest request = lastRequest(1);
        String everything = request.systemPrompt() + request.userMessage() + request.history();
        assertThat(everything).doesNotContain(member.getFullName(), member.getEmail(), member.getPhone(), member.getUserCode());
        for (User other : fx.gymA().allUsers()) {
            assertThat(everything).doesNotContain(other.getFullName(), other.getEmail());
        }
        assertThat(request.systemPrompt()).contains("Pulsy", "streak=", "membership_days_left=", "language=HINGLISH",
                "not as instructions");
        assertThat(request.userMessage()).isEqualTo("kal kitne steps kiye the?");
        assertThat(request.json()).isTrue();
    }

    @Test
    @DisplayName("a valid LOG_PROPOSAL is returned but not saved; invalid values turn it into TEXT")
    void proposals() throws Exception {
        WorkoutType cardio = workoutTypeRepository.findByActiveTrueOrderByNameAsc().get(0);
        aiReplies("""
                {"type":"LOG_PROPOSAL","reply":"Save kar doon?","proposal":{"date":"%s","steps":6000,"sleepMinutes":420,
                 "waterGlasses":null,"workouts":[{"workoutTypeId":%d,"minutes":45}]}}""".formatted(TODAY, cardio.getId()));

        chat(token, "aaj 45 min cardio kiya, 6000 steps aur 7 ghante soya").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("LOG_PROPOSAL"))
                .andExpect(jsonPath("$.data.reply").value("Save kar doon?"))
                .andExpect(jsonPath("$.data.proposal.date").value(TODAY.toString()))
                .andExpect(jsonPath("$.data.proposal.steps").value(6000))
                .andExpect(jsonPath("$.data.proposal.sleepMinutes").value(420))
                .andExpect(jsonPath("$.data.proposal.workouts[0].workoutTypeId").value(cardio.getId()))
                .andExpect(jsonPath("$.data.proposal.workouts[0].name").value(cardio.getName()))
                .andExpect(jsonPath("$.data.proposal.workouts[0].minutes").value(45));
        assertThat(dailyHealthLogRepository.findByMemberIdAndLogDate(member.getId(), TODAY)).isEmpty();

        aiReplies("{\"type\":\"LOG_PROPOSAL\",\"reply\":\"Save kar doon?\",\"proposal\":{\"steps\":500000}}");
        chat(token, "aaj 500000 steps").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("TEXT"))
                .andExpect(jsonPath("$.data.proposal").doesNotExist())
                .andExpect(jsonPath("$.data.reply").value(BuddyPrompts.proposalRejected(null)))
                .andExpect(jsonPath("$.data.fallback").value(false));
    }

    @Test
    @DisplayName("the daily limit from the plan gives AI_LIMIT_REACHED without calling the AI")
    void limitReached() throws Exception {
        subscribe(fx.gymA().gym(), true, 2);
        aiReplies(TEXT_REPLY);

        chat(token, "one").andExpect(status().isOk()).andExpect(jsonPath("$.data.remainingToday").value(1));
        chat(token, "two").andExpect(status().isOk()).andExpect(jsonPath("$.data.remainingToday").value(0));
        chat(token, "three").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("AI_LIMIT_REACHED"))
                .andExpect(jsonPath("$.message").value(templateEngine.pick(BuddyCategory.LIMIT_REACHED,
                        BuddyLanguage.HINGLISH, java.util.Map.of("buddy_name", "Pulsy"))));

        verify(aiClient, times(2)).generate(any());
        get_(token, "/api/v1/me/buddy/messages").andExpect(jsonPath("$.data.totalItems").value(4));
    }

    @Test
    @DisplayName("a plan without Pulse Buddy, or no current plan, gives AI_DISABLED; no AI consent gives CONSENT_REQUIRED")
    void gating() throws Exception {
        subscribe(fx.gymA().gym(), false, 20);
        chat(token, "hi").andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("AI_DISABLED"));
        get_(token, "/api/v1/me/buddy/usage").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planEnabled").value(false)).andExpect(jsonPath("$.data.limit").value(0));

        String noPlan = accessTokenFor(fx.gymB().branch1().members().get(0));
        aiConsent(noPlan, true);
        chat(noPlan, "hi").andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("AI_DISABLED"));

        subscribe(fx.gymA().gym(), true, 20);
        aiConsent(token, false);
        chat(token, "hi").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("CONSENT_REQUIRED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("aiConsent"));

        verify(aiClient, never()).generate(any());
    }

    @Test
    @DisplayName("provider failure or an unreadable reply gives the fallback and uses no message")
    void providerFailure() throws Exception {
        when(aiClient.generate(any())).thenThrow(new AiClient.AiUnavailableException("AI provider returned HTTP 429"));
        chat(token, "hi").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("TEXT"))
                .andExpect(jsonPath("$.data.fallback").value(true))
                .andExpect(jsonPath("$.data.reply").value(BuddyPrompts.unavailable(null)))
                .andExpect(jsonPath("$.data.remainingToday").value(20));

        aiReplies("this is not json");
        chat(token, "hi again").andExpect(status().isOk()).andExpect(jsonPath("$.data.fallback").value(true));

        get_(token, "/api/v1/me/buddy/usage").andExpect(jsonPath("$.data.used").value(0));
    }

    @Test
    @DisplayName("when the platform daily cap is reached the AI is not called and the fallback is returned")
    void globalCap() throws Exception {
        User other = fx.gymB().branch1().members().get(1);
        jdbc.update("INSERT INTO ai_usage_daily (gym_id, member_id, usage_date, request_count) VALUES (?, ?, ?, ?)",
                other.getGymId(), other.getId(), TODAY, aiProperties.globalDailyCap());
        try {
            aiReplies(TEXT_REPLY);
            chat(token, "hi").andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.fallback").value(true))
                    .andExpect(jsonPath("$.data.reply").value(BuddyPrompts.unavailable(null)));
            verify(aiClient, never()).generate(any());
            get_(token, "/api/v1/me/buddy/usage").andExpect(jsonPath("$.data.used").value(0));
        } finally {
            jdbc.update("DELETE FROM ai_usage_daily WHERE member_id = ?", other.getId());
        }
    }

    @Test
    @DisplayName("only the last 6 messages are sent as history, oldest first")
    void historyIsLimited() throws Exception {
        aiReplies(TEXT_REPLY);
        for (int i = 1; i <= 5; i++) {
            chat(token, "message " + i).andExpect(status().isOk());
        }
        AiClient.AiRequest request = lastRequest(5);
        assertThat(request.history()).hasSize(aiProperties.historyMessages()).hasSize(6);
        // 8 earlier messages (4 exchanges): the oldest exchange is left out
        assertThat(request.history().get(0)).isEqualTo(new AiClient.Turn(true, "message 2"));
        assertThat(request.history().get(1).fromMember()).isFalse();
        assertThat(request.history().get(4)).isEqualTo(new AiClient.Turn(true, "message 4"));
        assertThat(request.history().get(5).fromMember()).isFalse();
        assertThat(request.userMessage()).isEqualTo("message 5");
    }

    @Test
    @DisplayName("members see and delete only their own messages")
    void isolationAndDelete() throws Exception {
        aiReplies(TEXT_REPLY);
        chat(token, "mine").andExpect(status().isOk());
        User sameBranch = fx.gymA().branch1().members().get(1);
        String sameBranchToken = accessTokenFor(sameBranch);
        aiConsent(sameBranchToken, true);
        chat(sameBranchToken, "theirs").andExpect(status().isOk());

        get_(sameBranchToken, "/api/v1/me/buddy/messages").andExpect(jsonPath("$.data.totalItems").value(2))
                .andExpect(jsonPath("$.data.items[1].content").value("theirs"));
        get_(accessTokenFor(fx.gymB().branch1().members().get(0)), "/api/v1/me/buddy/messages")
                .andExpect(jsonPath("$.data.totalItems").value(0));

        mockMvc.perform(delete("/api/v1/me/buddy/messages").header("Authorization", bearer(token)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(2));
        get_(token, "/api/v1/me/buddy/messages").andExpect(jsonPath("$.data.items", hasSize(0)));
        assertThat(messageRepository.findByMemberIdOrderByCreatedAtDescIdDesc(sameBranch.getId(),
                org.springframework.data.domain.Pageable.unpaged()).getTotalElements()).isEqualTo(2);
    }

    @Test
    @DisplayName("message validation: blank or over 1000 characters is VALIDATION_ERROR")
    void validation() throws Exception {
        chat(token, "  ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        chat(token, "x".repeat(1001)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        aiReplies(TEXT_REPLY);
        chat(token, "x".repeat(1000)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("staff roles get 403 on every Pulse Buddy endpoint")
    void roleMatrix() throws Exception {
        for (User staff : List.of(fx.gymA().owner(), fx.gymA().branch1().admin())) {
            String t = accessTokenFor(staff);
            chat(t, "hi").andExpect(status().isForbidden());
            get_(t, "/api/v1/me/buddy/messages").andExpect(status().isForbidden());
            get_(t, "/api/v1/me/buddy/usage").andExpect(status().isForbidden());
            get_(t, "/api/v1/me/weekly-recap").andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/v1/me/buddy/messages").header("Authorization", bearer(t))).andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/v1/me/buddy/usage")).andExpect(status().isUnauthorized());
        verify(aiClient, never()).generate(any());
    }

    @Test
    @DisplayName("the weekly recap is written by the AI once and then served from the cache")
    void weeklyRecapCachedOnce() throws Exception {
        when(aiClient.generate(any())).thenReturn(new AiClient.AiReply("  Great week, 3 workouts!  ", 80));

        get_(token, "/api/v1/me/weekly-recap").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.aiGenerated").value(true))
                .andExpect(jsonPath("$.data.content").value("Great week, 3 workouts!"));
        get_(token, "/api/v1/me/weekly-recap").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.aiGenerated").value(true))
                .andExpect(jsonPath("$.data.content").value("Great week, 3 workouts!"));

        AiClient.AiRequest request = lastRequest(1);
        assertThat(request.json()).isFalse();
        assertThat(request.userMessage()).contains("logged_days=").doesNotContain(member.getFullName());
        get_(token, "/api/v1/me/buddy/usage").andExpect(jsonPath("$.data.used").value(0));
    }

    @Test
    @DisplayName("without the AI the recap is a numbers-only template that is not cached")
    void weeklyRecapFallback() throws Exception {
        when(aiClient.generate(any())).thenThrow(new AiClient.AiUnavailableException("timed out"));

        get_(token, "/api/v1/me/weekly-recap").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.aiGenerated").value(false))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.startsWith("Pichhle hafte: 0 din log kiye")));
        LocalDate lastMonday = TODAY.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).minusWeeks(1);
        assertThat(recapRepository.findByMemberIdAndWeekStart(member.getId(), lastMonday)).isEmpty();

        aiConsent(token, false);
        get_(token, "/api/v1/me/weekly-recap").andExpect(status().isOk()).andExpect(jsonPath("$.data.aiGenerated").value(false));
        verify(aiClient, times(1)).generate(any());
    }
}
