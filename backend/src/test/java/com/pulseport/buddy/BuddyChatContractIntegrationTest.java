package com.pulseport.buddy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.health.WorkoutTypeRepository;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.support.IntegrationTestSupport;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The exact JSON of POST /me/buddy/chat for every reply variant, through the real Gemini HTTP client
 * against a local server that answers like scripts/gemini-stub.mjs (Round 1 #1). Only the envelope
 * leaves out nulls: inside data every field is present and absent values are JSON null.
 */
class BuddyChatContractIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final MockWebServer GEMINI = start();

    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private WorkoutTypeRepository workoutTypeRepository;

    private String token;

    private static MockWebServer start() {
        MockWebServer server = new MockWebServer();
        try {
            server.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return server;
    }

    @DynamicPropertySource
    static void gemini(DynamicPropertyRegistry registry) {
        registry.add("pulseport.ai.base-url", () -> GEMINI.url("/").toString().replaceAll("/$", ""));
        registry.add("pulseport.ai.api-key", () -> "dummy");
    }

    @AfterAll
    static void stop() throws IOException {
        GEMINI.shutdown();
    }

    @BeforeEach
    void setUp() throws Exception {
        Gym gym = createTenantFixture().gymA().gym();
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(5)
                .aiBuddyEnabled(true).aiDailyLimitPerMember(3).build());
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(TODAY.minusDays(5)).endDate(TODAY.plusDays(25)).graceEndDate(TODAY.plusDays(32))
                .status(SubscriptionStatus.ACTIVE).amountPaid(new BigDecimal("999.00")).build());
        User member = userRepository.findAll().stream()
                .filter(u -> gym.getId().equals(u.getGymId()) && u.getRole() == com.pulseport.security.Role.MEMBER).findFirst().orElseThrow();
        member.setUserCode("MB" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase());
        token = bearer(accessTokenFor(userRepository.save(member)));
        mockMvc.perform(put("/api/v1/me/settings").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"aiConsent\":true}")).andExpect(status().isOk());
    }

    /** A Gemini generateContent answer whose model text is {@code text}. */
    private static MockResponse gemini(String text) {
        try {
            String body = JSON.writeValueAsString(JSON.createObjectNode().set("candidates", JSON.createArrayNode().add(
                    JSON.createObjectNode().put("finishReason", "STOP").set("content", JSON.createObjectNode().put("role", "model")
                            .set("parts", JSON.createArrayNode().add(JSON.createObjectNode().put("text", text)))))));
            JsonNode withUsage = JSON.readTree(body);
            ((com.fasterxml.jackson.databind.node.ObjectNode) withUsage).set("usageMetadata",
                    JSON.createObjectNode().put("totalTokenCount", 160));
            return new MockResponse().setHeader("Content-Type", "application/json").setBody(JSON.writeValueAsString(withUsage));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private MockHttpServletResponse chat() throws Exception {
        return mockMvc.perform(post("/api/v1/me/buddy/chat").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"hello\"}")).andReturn().getResponse();
    }

    private static JsonNode body(MockHttpServletResponse response) throws Exception {
        return JSON.readTree(response.getContentAsString(StandardCharsets.UTF_8));
    }

    private static Set<String> keys(JsonNode node) {
        Set<String> keys = new TreeSet<>();
        node.fieldNames().forEachRemaining(keys::add);
        return keys;
    }

    @Test
    @DisplayName("TEXT and LOG_PROPOSAL (values only, workout only) with their exact keys; absent values are JSON null")
    void replyVariants() throws Exception {
        long run = workoutTypeRepository.findByActiveTrueOrderByNameAsc().get(0).getId();

        GEMINI.enqueue(gemini("{\"type\":\"TEXT\",\"reply\":\"Great effort today!\"}"));
        JsonNode text = body(chat()).get("data");
        assertThat(keys(text)).containsExactly("fallback", "proposal", "remainingToday", "reply", "type");
        assertThat(text.get("proposal").isNull()).isTrue();
        assertThat(text.get("type").asText()).isEqualTo("TEXT");
        assertThat(text.get("fallback").asBoolean()).isFalse();

        GEMINI.enqueue(gemini("{\"type\":\"LOG_PROPOSAL\",\"reply\":\"Log it?\",\"proposal\":{\"steps\":8000,\"sleepMinutes\":420,\"waterGlasses\":6}}"));
        JsonNode values = body(chat()).get("data");
        assertThat(keys(values)).containsExactly("fallback", "proposal", "remainingToday", "reply", "type");
        assertThat(keys(values.get("proposal"))).containsExactly("date", "sleepMinutes", "steps", "waterGlasses", "workouts");
        assertThat(values.get("proposal").get("workouts").isArray()).isTrue();
        assertThat(values.get("proposal").get("workouts")).isEmpty();
        assertThat(values.get("proposal").get("date").asText()).isEqualTo(TODAY.toString());

        GEMINI.enqueue(gemini("{\"type\":\"LOG_PROPOSAL\",\"reply\":\"Log the run?\",\"proposal\":{\"workouts\":[{\"workoutTypeId\":" + run
                + ",\"minutes\":30}]}}"));
        JsonNode workout = body(chat()).get("data");
        assertThat(keys(workout.get("proposal"))).containsExactly("date", "sleepMinutes", "steps", "waterGlasses", "workouts");
        assertThat(workout.get("proposal").get("steps").isNull()).as("not proposed: null").isTrue();
        assertThat(workout.get("proposal").get("sleepMinutes").isNull()).isTrue();
        assertThat(workout.get("proposal").get("waterGlasses").isNull()).isTrue();
        assertThat(keys(workout.get("proposal").get("workouts").get(0))).containsExactly("minutes", "name", "workoutTypeId");
    }

    @Test
    @DisplayName("rejected proposal, invalid JSON, provider error and a safety block: TEXT, no proposal key; the last three are fallbacks")
    void rejectedAndFallbacks() throws Exception {
        GEMINI.enqueue(gemini("{\"type\":\"LOG_PROPOSAL\",\"reply\":\"Logging now\",\"proposal\":{\"steps\":999999}}"));
        JsonNode rejected = body(chat()).get("data");
        assertThat(keys(rejected)).containsExactly("fallback", "proposal", "remainingToday", "reply", "type");
        assertThat(rejected.get("proposal").isNull()).isTrue();
        assertThat(rejected.get("type").asText()).isEqualTo("TEXT");
        assertThat(rejected.get("fallback").asBoolean()).isFalse();

        GEMINI.enqueue(gemini("Sure! I logged that for you."));
        GEMINI.enqueue(new MockResponse().setResponseCode(500).setBody("{\"error\":{\"code\":500}}"));
        GEMINI.enqueue(new MockResponse().setHeader("Content-Type", "application/json").setBody("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}"));
        for (int i = 0; i < 3; i++) {
            JsonNode fallback = body(chat()).get("data");
            assertThat(keys(fallback)).containsExactly("fallback", "proposal", "remainingToday", "reply", "type");
            assertThat(fallback.get("proposal").isNull()).isTrue();
            assertThat(fallback.get("fallback").asBoolean()).isTrue();
            assertThat(fallback.get("type").asText()).isEqualTo("TEXT");
            assertThat(fallback.get("remainingToday").asInt()).as("a fallback gives the message back").isEqualTo(2);
        }
    }

    @Test
    @DisplayName("daily limit reached: 429 AI_LIMIT_REACHED, an envelope without data")
    void limitReached() throws Exception {
        for (int i = 0; i < 3; i++) {
            GEMINI.enqueue(gemini("{\"type\":\"TEXT\",\"reply\":\"ok\"}"));
            assertThat(chat().getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse limited = chat();
        assertThat(limited.getStatus()).isEqualTo(429);
        JsonNode envelope = body(limited);
        assertThat(envelope.get("success").asBoolean()).isFalse();
        assertThat(envelope.get("errorCode").asText()).isEqualTo("AI_LIMIT_REACHED");
        assertThat(envelope.has("data")).isFalse();
        assertThat(envelope.get("message").asText()).isNotBlank();
    }
}
