package com.pulseport.buddy;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.buddy.ai.AiClient;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.jobs.DailyJobStep;
import com.pulseport.member.BuddyLanguage;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.in;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M5.3: Pulse Buddy chat gating, limits, fallback, proposals, privacy, history, recap, retention and AI usage. */
class BuddyChatIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private BuddyMessageTemplateRepository templateRepository;
    @Autowired private AiMessageRepository messageRepository;
    @Autowired private DailyHealthLogRepository dailyRepository;
    @Autowired private List<DailyJobStep> steps;
    @Autowired private JdbcTemplate jdbc;

    private TenantFixture fx;
    private User member;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribe(fx.gymA().gym(), true, 3);
        member = fx.gymA().branch1().members().get(0);
        member.setFullName("Rahul Sharma");
        member.setPhone("9876501234");
        member.setUserCode("GYMT-M0042");
        member = userRepository.save(member);
        token = accessTokenFor(member);
        consent(token);
    }

    private void subscribe(Gym gym, boolean ai, int limit) {
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(3)
                .aiBuddyEnabled(ai).aiDailyLimitPerMember(limit).build());
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(TODAY.minusDays(5)).endDate(TODAY.plusDays(25)).graceEndDate(TODAY.plusDays(32))
                .status(SubscriptionStatus.ACTIVE).amountPaid(new BigDecimal("999.00")).build());
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String t) throws Exception {
        return mockMvc.perform(request.header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON));
    }

    private void consent(String t) throws Exception {
        call(put("/api/v1/me/settings").content("{\"aiConsent\": true}"), t).andExpect(status().isOk());
    }

    private ResultActions chat(String t, String message) throws Exception {
        return call(post("/api/v1/me/buddy/chat").content("{\"message\": \"%s\"}".formatted(message)), t);
    }

    private List<String> templates(BuddyTemplateCategory category, String condition) {
        return templateRepository.findByCategoryAndActiveTrueOrderByIdAsc(category).stream()
                .filter(t -> t.getLanguage() == BuddyLanguage.HINGLISH && t.getConditionKey().equals(condition))
                .map(BuddyMessageTemplate::getMessageText).toList();
    }

    @Test
    @DisplayName("plan without Pulse Buddy: AI_DISABLED (403) and usage says so; no AI call")
    void aiDisabled() throws Exception {
        String other = accessTokenFor(fx.gymB().branch1().members().get(0)); // gym B has no subscription
        consent(other);
        chat(other, "hi").andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("AI_DISABLED"));
        subscribe(fx.gymB().gym(), false, 20);
        chat(other, "hi").andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("AI_DISABLED"));
        call(get("/api/v1/me/buddy/usage"), other).andExpect(jsonPath("$.data.aiEnabled").value(false))
                .andExpect(jsonPath("$.data.limit").value(0));
        assertThat(fakeAiClient.requests()).isEmpty();
    }

    @Test
    @DisplayName("no AI consent: CONSENT_REQUIRED (422); no AI call")
    void consentRequired() throws Exception {
        String t = accessTokenFor(fx.gymA().branch1().members().get(1));
        chat(t, "hi").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.errorCode").value("CONSENT_REQUIRED"));
        call(get("/api/v1/me/buddy/usage"), t).andExpect(jsonPath("$.data.aiEnabled").value(true))
                .andExpect(jsonPath("$.data.consentGiven").value(false));
        assertThat(fakeAiClient.requests()).isEmpty();
    }

    @Test
    @DisplayName("a reply is counted; the request carries guardrails and context but no name, email, phone or member code")
    void textReplyWithoutPii() throws Exception {
        chat(token, "aaj mann nahi kar raha").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("TEXT"))
                .andExpect(jsonPath("$.data.reply").value("Keep going, champ!"))
                .andExpect(jsonPath("$.data.proposal").value(nullValue()))
                .andExpect(jsonPath("$.data.usage.used").value(1))
                .andExpect(jsonPath("$.data.usage.remaining").value(2));

        AiClient.AiRequest sent = fakeAiClient.requests().get(0);
        String everything = sent.systemInstruction() + sent.turns();
        assertThat(everything).doesNotContain("Rahul", "Sharma", member.getEmail(), "9876501234", "GYMT-M0042",
                fx.gymA().gym().getName(), fx.gymA().branch1().branch().getName(), TODAY.toString());
        assertThat(sent.systemInstruction()).contains("\"Pulsy\"", "Hinglish", "streak_days=", "membership_days_left=");
        assertThat(sent.turns()).last().isEqualTo(new AiClient.Turn(AiClient.Role.USER, "aaj mann nahi kar raha"));
        assertThat(sent.maxOutputTokens()).isEqualTo(300);
    }

    @Test
    @DisplayName("LOG_PROPOSAL: values validated (out of range dropped) and nothing is saved until the member confirms")
    void logProposal() throws Exception {
        fakeAiClient.answer("""
                {"type":"LOG_PROPOSAL","reply":"Save kar doon?","proposal":{"daysAgo":0,"steps":6000,"waterGlasses":99,
                 "sleepMinutes":420,"workouts":[]}}""");
        chat(token, "6000 steps, 99 glass paani, 7 ghante soya").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("LOG_PROPOSAL"))
                .andExpect(jsonPath("$.data.proposal.date").value(TODAY.toString()))
                .andExpect(jsonPath("$.data.proposal.steps").value(6000))
                .andExpect(jsonPath("$.data.proposal.sleepMinutes").value(420))
                .andExpect(jsonPath("$.data.proposal.waterGlasses").value(nullValue()));
        assertThat(dailyRepository.findByMemberIdAndLogDate(member.getId(), TODAY)).isEmpty();
    }

    @Test
    @DisplayName("provider failure (429, timeout): AI_UNAVAILABLE template as FALLBACK, not counted, never a 500")
    void fallback() throws Exception {
        fakeAiClient.fail("HTTP 429");
        chat(token, "hello").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("FALLBACK"))
                .andExpect(jsonPath("$.data.reply", in(templates(BuddyTemplateCategory.AI_UNAVAILABLE, "ANY"))))
                .andExpect(jsonPath("$.data.usage.used").value(0));
        fakeAiClient.fail("timeout");
        chat(token, "hello again").andExpect(jsonPath("$.data.type").value("FALLBACK"));
        fakeAiClient.answer("not json at all");
        chat(token, "third").andExpect(jsonPath("$.data.type").value("FALLBACK"));
        call(get("/api/v1/me/buddy/usage"), token).andExpect(jsonPath("$.data.used").value(0))
                .andExpect(jsonPath("$.data.remaining").value(3));
    }

    @Test
    @DisplayName("daily limit: the next message is AI_LIMIT_REACHED (429) with the limit template; no AI call")
    void limitReached() throws Exception {
        for (int i = 0; i < 3; i++) {
            chat(token, "msg " + i).andExpect(status().isOk());
        }
        chat(token, "one more").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("AI_LIMIT_REACHED"))
                .andExpect(jsonPath("$.message", in(templates(BuddyTemplateCategory.LIMIT_REACHED, "ANY"))));
        assertThat(fakeAiClient.requests()).hasSize(3);
        call(get("/api/v1/me/buddy/usage"), token).andExpect(jsonPath("$.data.remaining").value(0));
    }

    @Test
    @DisplayName("global daily cap: once the platform used its quota every member gets AI_LIMIT_REACHED")
    void globalCap() throws Exception {
        User heavy = fx.gymB().branch1().members().get(0);
        jdbc.update("INSERT INTO ai_usage_daily (gym_id, member_id, usage_date, request_count) VALUES (?, ?, ?, 1000)",
                heavy.getGymId(), heavy.getId(), TODAY);
        try {
            chat(token, "hi").andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.errorCode").value("AI_LIMIT_REACHED"));
        } finally {
            jdbc.update("DELETE FROM ai_usage_daily WHERE member_id = ?", heavy.getId());
        }
    }

    @Test
    @DisplayName("message longer than the limit: VALIDATION_ERROR; only members may chat")
    void validationAndRoles() throws Exception {
        chat(token, "x".repeat(1001)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        chat(accessTokenFor(fx.gymA().owner()), "hi").andExpect(status().isForbidden());
        call(get("/api/v1/me/buddy/messages"), accessTokenFor(fx.gymA().branch1().admin())).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("history: cursor pages oldest first; another member's messages are never visible, sent or cleared")
    void historyIsolation() throws Exception {
        User other = fx.gymA().branch1().members().get(1);
        String otherToken = accessTokenFor(other);
        consent(otherToken);
        chat(otherToken, "other secret").andExpect(status().isOk());
        for (int i = 0; i < 3; i++) {
            chat(token, "mine " + i).andExpect(status().isOk());
        }
        // the history sent to the AI holds only the caller's own messages, at most 6
        AiClient.AiRequest last = fakeAiClient.requests().get(fakeAiClient.requests().size() - 1);
        assertThat(last.turns().toString()).doesNotContain("other secret");
        assertThat(last.turns()).hasSize(5);

        String first = call(get("/api/v1/me/buddy/messages?size=4"), token).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(4)))
                .andExpect(jsonPath("$.data.items[0].content").value("mine 1"))
                .andExpect(jsonPath("$.data.items[0].sender").value("MEMBER"))
                .andExpect(jsonPath("$.data.items[1].sender").value("BUDDY"))
                .andExpect(jsonPath("$.data.items[*].content", not(hasItem("other secret"))))
                .andReturn().getResponse().getContentAsString();
        long cursor = ((Number) JsonPath.read(first, "$.data.nextBefore")).longValue();
        call(get("/api/v1/me/buddy/messages?size=4&before=" + cursor), token)
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].content").value("mine 0"))
                .andExpect(jsonPath("$.data.nextBefore").value(nullValue()));

        call(delete("/api/v1/me/buddy/messages"), token).andExpect(status().isOk());
        call(get("/api/v1/me/buddy/messages"), token).andExpect(jsonPath("$.data.items", hasSize(0)));
        call(get("/api/v1/me/buddy/messages"), otherToken).andExpect(jsonPath("$.data.items", hasSize(2)));
    }

    @Test
    @DisplayName("weekly recap: numbers-only template without logs; AI text once per week, then cached; failure falls back")
    void weeklyRecap() throws Exception {
        call(get("/api/v1/me/weekly-recap"), token).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.source").value("TEMPLATE"))
                .andExpect(jsonPath("$.data.text", in(templates(BuddyTemplateCategory.WEEKLY_RECAP, "NO_LOGS"))));
        assertThat(fakeAiClient.requests()).isEmpty();

        LocalDate lastMonday = TODAY.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);
        dailyRepository.save(DailyHealthLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .logDate(lastMonday.plusDays(2)).steps(7500).createdAt(Instant.now()).build());

        fakeAiClient.fail("HTTP 503");
        call(get("/api/v1/me/weekly-recap"), token)
                .andExpect(jsonPath("$.data.source").value("TEMPLATE"))
                .andExpect(jsonPath("$.data.text").value("Pichhle hafte 1 din log kiya: 7,500 steps aur 0 workouts. Is hafte bhi aise hi chalo!"));

        fakeAiClient.answer("Is hafte 7,500 steps, badhiya! Agle hafte ek aur din jodo.");
        call(get("/api/v1/me/weekly-recap"), token)
                .andExpect(jsonPath("$.data.source").value("AI"))
                .andExpect(jsonPath("$.data.weekStart").value(lastMonday.toString()))
                .andExpect(jsonPath("$.data.summary.loggedDays").value(1));
        call(get("/api/v1/me/weekly-recap"), token)
                .andExpect(jsonPath("$.data.source").value("AI"))
                .andExpect(jsonPath("$.data.text").value("Is hafte 7,500 steps, badhiya! Agle hafte ek aur din jodo."));
        assertThat(fakeAiClient.requests()).hasSize(2); // the failed call and the one that was cached
        assertThat(fakeAiClient.requests().get(1).systemInstruction()).contains("total_steps=7500").doesNotContain("Rahul");
        // recaps do not use the member's message allowance
        call(get("/api/v1/me/buddy/usage"), token).andExpect(jsonPath("$.data.used").value(0));
    }

    @Test
    @DisplayName("retention step deletes chats older than 30 days and is idempotent")
    void retention() throws Exception {
        chat(token, "recent").andExpect(status().isOk());
        AiMessage old = messageRepository.save(AiMessage.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).sender(AiMessage.Sender.MEMBER).content("old")
                .createdAt(Instant.now().minus(31, ChronoUnit.DAYS)).build());

        DailyJobStep retention = steps.stream().filter(s -> s.name().equals("BUDDY_CHATS_DELETED")).findFirst().orElseThrow();
        assertThat(retention.order()).isEqualTo(950);
        assertThat(retention.run(TODAY).changed()).isGreaterThanOrEqualTo(1);
        assertThat(messageRepository.findById(old.getId())).isEmpty();
        assertThat(retention.run(TODAY).changed()).isZero();
        call(get("/api/v1/me/buddy/messages"), token).andExpect(jsonPath("$.data.items", hasSize(2)));
    }

    @Test
    @DisplayName("platform AI usage: per day and per gym counts without content; Platform Admin only")
    void platformUsage() throws Exception {
        chat(token, "count me").andExpect(status().isOk());
        String admin = accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null));
        String body = call(get("/api/v1/platform/ai-usage"), admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.to").value(TODAY.toString()))
                .andExpect(jsonPath("$.data.globalDailyCap").value(1000))
                .andExpect(jsonPath("$.data.gyms[?(@.gymId == " + member.getGymId() + ")].requests").value(hasItem(1)))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("count me").doesNotContain("Keep going");
        call(get("/api/v1/platform/ai-usage?from=2026-01-01&to=2026-12-31"), admin).andExpect(status().isBadRequest());
        call(get("/api/v1/platform/ai-usage"), token).andExpect(status().isForbidden());
    }
}
