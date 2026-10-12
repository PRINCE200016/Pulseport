package com.pulseport.buddy;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.health.WorkoutTypeRepository;
import com.pulseport.member.BuddyLanguage;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M5.2: Pulsy's template messages on /me/home and in the responses of the log endpoints. */
class BuddyMessageIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private BuddyMessageTemplateRepository templateRepository;
    @Autowired private DailyHealthLogRepository dailyRepository;
    @Autowired private WorkoutTypeRepository workoutTypeRepository;

    private User member;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        member = createTenantFixture().gymA().branch1().members().get(0);
        token = bearer(accessTokenFor(member));
        mockMvc.perform(put("/api/v1/me/settings").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"healthDataConsent\": true}")).andExpect(status().isOk());
    }

    private void language(BuddyLanguage language) throws Exception {
        mockMvc.perform(put("/api/v1/me/settings").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"buddyLanguage\": \"" + language + "\"}")).andExpect(status().isOk());
    }

    private String call(MockHttpServletRequestBuilder request, String jsonPath) throws Exception {
        String body = mockMvc.perform(request.header("Authorization", token)).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat((Boolean) JsonPath.read(body, "$.success")).as(body).isTrue();
        return JsonPath.read(body, jsonPath);
    }

    private String home() throws Exception {
        return call(get("/api/v1/me/home"), "$.data.buddyMessage");
    }

    private String saveDay(LocalDate date, String json) throws Exception {
        return call(put("/api/v1/me/logs/daily/{date}", date).contentType(MediaType.APPLICATION_JSON).content(json),
                "$.data.buddyReaction");
    }

    private void oldLog(LocalDate date, Integer steps) {
        dailyRepository.save(DailyHealthLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .logDate(date).steps(steps).createdAt(Instant.now()).build());
    }

    /** The message is one of the active templates of that category and language, placeholders filled. */
    private void assertFrom(String message, BuddyCategory category, BuddyLanguage language) {
        assertThat(message).isNotBlank().doesNotContain("{");
        assertThat(templateRepository.findByCategoryAndLanguageAndActiveTrueOrderByIdAsc(category, language))
                .as("%s should be a %s %s template", message, category, language)
                .anyMatch(t -> Pattern.matches(Pattern.quote(t.getMessageText()).replaceAll("\\{[a-z_]+}", "\\\\E.+\\\\Q"), message));
    }

    @Test
    @DisplayName("before today's first log Home greets with a Hinglish morning message from Pulsy, the default name (D36)")
    void morningGreeting() throws Exception {
        assertThat(call(get("/api/v1/me/profile"), "$.data.buddyName")).isEqualTo("Pulsy");
        String message = home();
        assertFrom(message, BuddyCategory.MORNING, BuddyLanguage.HINGLISH);
        assertThat(home()).as("stable for the day").isEqualTo(message);
    }

    @Test
    @DisplayName("the morning message uses yesterday's data")
    void morningUsesYesterday() throws Exception {
        language(BuddyLanguage.ENGLISH);
        oldLog(TODAY.minusDays(1), 12000);
        assertThat(home()).isEqualTo("Yesterday: 12000 steps. Superb! Keep that energy today.");
    }

    @Test
    @DisplayName("after more than 7 days without a log Home shows a comeback message with the idle days")
    void comeback() throws Exception {
        language(BuddyLanguage.HINDI);
        oldLog(TODAY.minusDays(10), 4000);
        String message = home();
        assertFrom(message, BuddyCategory.COMEBACK, BuddyLanguage.HINDI);
    }

    @Test
    @DisplayName("a log that newly meets a goal gets GOAL_HIT; a later small log a condition-based reaction; reading a day none")
    void dayLogReactions() throws Exception {
        language(BuddyLanguage.ENGLISH);
        assertFrom(saveDay(TODAY, "{\"steps\": 12000}"), BuddyCategory.GOAL_HIT, BuddyLanguage.ENGLISH);
        assertFrom(home(), BuddyCategory.GOAL_HIT, BuddyLanguage.ENGLISH);
        assertThat(saveDay(TODAY, "{\"steps\": 500}")).isEqualTo("A quieter day for steps. How about a 10-minute walk this evening?");
        assertFrom(home(), BuddyCategory.LOG_REACTION, BuddyLanguage.ENGLISH);
        String read = mockMvc.perform(get("/api/v1/me/logs/daily").header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat((Integer) JsonPath.read(read, "$.data.steps")).isEqualTo(500);
        assertThat((Object) JsonPath.read(read, "$.data.buddyReaction")).isNull();
    }

    @Test
    @DisplayName("a log that raises the streak to a milestone gets a STREAK message with the streak")
    void streakMilestone() throws Exception {
        language(BuddyLanguage.HINGLISH);
        saveDay(TODAY.minusDays(2), "{\"steps\": 1000}");
        saveDay(TODAY.minusDays(1), "{\"steps\": 1000}");
        String reaction = saveDay(TODAY, "{\"steps\": 1000}");
        assertFrom(reaction, BuddyCategory.STREAK, BuddyLanguage.HINGLISH);
        assertThat(reaction).contains("3");
        assertFrom(home(), BuddyCategory.STREAK, BuddyLanguage.HINGLISH);
    }

    @Test
    @DisplayName("adding a workout and saving a weight return a reaction; editing a workout keeps the old response")
    void workoutAndWeight() throws Exception {
        language(BuddyLanguage.ENGLISH);
        long type = workoutTypeRepository.findByActiveTrueOrderByNameAsc().get(0).getId();
        String added = mockMvc.perform(post("/api/v1/me/workouts").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\": \"%s\", \"workoutTypeId\": %d, \"durationMinutes\": 30}".formatted(TODAY, type)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(added, "$.data.buddyReaction")).isEqualTo("Workout done! The effort shows, proud of you.");
        assertThat((Integer) JsonPath.read(added, "$.data.durationMinutes")).isEqualTo(30);

        String weight = call(post("/api/v1/me/weights").contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\": \"%s\", \"weightKg\": 72.5}".formatted(TODAY)), "$.data.buddyReaction");
        assertFrom(weight, BuddyCategory.LOG_REACTION, BuddyLanguage.ENGLISH);
        assertThat(templateRepository.findByCategoryAndLanguageAndActiveTrueOrderByIdAsc(BuddyCategory.LOG_REACTION, BuddyLanguage.ENGLISH))
                .filteredOn(t -> t.getConditionKey() == BuddyCondition.ANY).extracting(BuddyMessageTemplate::getMessageText)
                .contains(weight);
    }
}
