package com.pulseport.buddy;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.health.WorkoutTypeRepository;
import com.pulseport.member.BuddyLanguage;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.in;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M5.2: platform template CRUD (audited), the Home message with Pulsy, and reactions after log saves. */
class BuddyTemplateIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private BuddyMessageTemplateRepository templateRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private WorkoutTypeRepository workoutTypeRepository;

    private TenantFixture fx;
    private String admin;
    private User member;
    private String memberToken;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        admin = accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null));
        member = fx.gymA().branch1().members().get(0);
        memberToken = accessTokenFor(member);
    }

    private ResultActions call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String token)
            throws Exception {
        return mockMvc.perform(request.header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON));
    }

    private List<String> texts(BuddyTemplateCategory category, BuddyLanguage language, String condition) {
        return templateRepository.findByCategoryAndActiveTrueOrderByIdAsc(category).stream()
                .filter(t -> t.getLanguage() == language && t.getConditionKey().equals(condition))
                .map(t -> t.getMessageText().replace("{buddy}", "Pulsy")).toList();
    }

    @Test
    @DisplayName("seed: every category has an active template in Hinglish, Hindi and English")
    void seedCoversEveryCategoryAndLanguage() {
        for (BuddyTemplateCategory category : BuddyTemplateCategory.values()) {
            for (BuddyLanguage language : BuddyLanguage.values()) {
                assertThat(texts(category, language, "ANY")).as(category + " " + language).isNotEmpty();
            }
        }
    }

    @Test
    @DisplayName("platform admin: create, filter, update and delete a template; each change is audited")
    void crud() throws Exception {
        String body = call(post("/api/v1/platform/buddy-templates").content("""
                {"category": "STREAK", "language": "ENGLISH", "conditionKey": "streak_gte_7",
                 "messageText": "  {streak} days, {name}!  ", "active": false}
                """), admin)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.conditionKey").value("STREAK_GTE_7"))
                .andExpect(jsonPath("$.data.messageText").value("{streak} days, {name}!"))
                .andExpect(jsonPath("$.data.active").value(false))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.data.id")).longValue();

        call(get("/api/v1/platform/buddy-templates?category=STREAK&language=ENGLISH"), admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].category", everyItem(is("STREAK"))))
                .andExpect(jsonPath("$.data[*].language", everyItem(is("ENGLISH"))))
                .andExpect(jsonPath("$.data[?(@.id == " + id + ")]").exists());

        call(put("/api/v1/platform/buddy-templates/{id}", id).content("""
                {"category": "STREAK", "language": "HINDI", "messageText": "लगातार {streak} दिन"}
                """), admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.language").value("HINDI"))
                .andExpect(jsonPath("$.data.conditionKey").value("ANY"))
                .andExpect(jsonPath("$.data.active").value(false)); // null keeps the current value

        call(delete("/api/v1/platform/buddy-templates/{id}", id), admin).andExpect(status().isOk());
        assertThat(templateRepository.findById(id)).isEmpty();
        call(delete("/api/v1/platform/buddy-templates/{id}", id), admin)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));

        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("BUDDY_TEMPLATE", id))
                .extracting(AuditLog::getAction)
                .containsExactly("BUDDY_TEMPLATE_CREATED", "BUDDY_TEMPLATE_UPDATED", "BUDDY_TEMPLATE_DELETED");
    }

    @Test
    @DisplayName("validation: unknown condition, unknown placeholder and missing fields are field errors")
    void validation() throws Exception {
        call(post("/api/v1/platform/buddy-templates").content("""
                {"category": "COMEBACK", "language": "ENGLISH", "conditionKey": "STEPS_GOAL", "messageText": "Hi"}
                """), admin)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("conditionKey"));
        call(post("/api/v1/platform/buddy-templates").content("""
                {"category": "COMEBACK", "language": "ENGLISH", "messageText": "Hi {email}"}
                """), admin)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("messageText"));
        call(post("/api/v1/platform/buddy-templates").content("{\"messageText\": \"\"}"), admin)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("only the Platform Admin manages templates")
    void roles() throws Exception {
        call(get("/api/v1/platform/buddy-templates"), memberToken).andExpect(status().isForbidden());
        call(get("/api/v1/platform/buddy-templates"), accessTokenFor(fx.gymA().owner())).andExpect(status().isForbidden());
        call(post("/api/v1/platform/buddy-templates").content("""
                {"category": "COMEBACK", "language": "ENGLISH", "messageText": "Hi"}
                """), accessTokenFor(fx.gymA().branch1().admin())).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Home: buddy is Pulsy by default; the day's message follows the buddy language")
    void homeMessage() throws Exception {
        call(get("/api/v1/me/home"), memberToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.buddyName").value("Pulsy"))
                .andExpect(jsonPath("$.data.buddyMessage", in(texts(BuddyTemplateCategory.MORNING, BuddyLanguage.HINGLISH, "ANY"))));

        call(put("/api/v1/me/settings").content("{\"buddyLanguage\": \"HINDI\", \"buddyName\": \"Sakha\"}"), memberToken)
                .andExpect(status().isOk());
        List<String> hindi = texts(BuddyTemplateCategory.MORNING, BuddyLanguage.HINDI, "ANY").stream()
                .map(t -> t.replace("Pulsy", "Sakha")).toList();
        call(get("/api/v1/me/home"), memberToken)
                .andExpect(jsonPath("$.data.buddyName").value("Sakha"))
                .andExpect(jsonPath("$.data.buddyMessage", in(hindi)));
    }

    @Test
    @DisplayName("a log save answers with a Buddy reaction; a step goal met today gives the goal-hit message")
    void reactionAfterLogSave() throws Exception {
        call(put("/api/v1/me/settings").content("{\"healthDataConsent\": true}"), memberToken).andExpect(status().isOk());

        call(put("/api/v1/me/logs/daily/{date}", TODAY.minusDays(2)).content("{\"sleepMinutes\": 300}"), memberToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.buddyReaction").value("Saved. Sirf 5 ghante ki neend? Aaj thoda jaldi so jaana 😴"));

        call(put("/api/v1/me/logs/daily/{date}", TODAY).content("{\"steps\": 12000}"), memberToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.buddyReaction").value("Steps goal poora! Aaj 12,000 steps ho gaye 🎉"));

        Long type = workoutTypeRepository.findByActiveTrueOrderByNameAsc().get(0).getId();
        call(post("/api/v1/me/workouts").content("{\"date\": \"%s\", \"workoutTypeId\": %d, \"durationMinutes\": 40}"
                .formatted(TODAY.minusDays(1), type)), memberToken)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.buddyReaction").value("40 min workout done! Body thank you bolegi 💪"));

        // Reading a day never carries a reaction
        call(get("/api/v1/me/logs/daily?date=" + TODAY), memberToken).andExpect(jsonPath("$.data.buddyReaction").value(org.hamcrest.Matchers.nullValue()));
        // Home now shows the goal-hit message of today
        call(get("/api/v1/me/home"), memberToken)
                .andExpect(jsonPath("$.data.buddyMessage").value("Steps goal poora! Aaj 12,000 steps ho gaye 🎉"));
    }
}
