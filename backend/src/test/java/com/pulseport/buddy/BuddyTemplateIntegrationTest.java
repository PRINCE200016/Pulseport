package com.pulseport.buddy;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.member.BuddyLanguage;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M5.2: seeded Buddy templates and their Platform Admin management. */
class BuddyTemplateIntegrationTest extends IntegrationTestSupport {

    private static final String TEMPLATES = "/api/v1/platform/buddy-templates";

    @Autowired private BuddyMessageTemplateRepository repository;
    @Autowired private AuditLogRepository auditLogRepository;

    @Test
    @DisplayName("every category has active templates in Hinglish, Hindi and English, without personal placeholders")
    void seeded() {
        for (BuddyCategory category : BuddyCategory.values()) {
            for (BuddyLanguage language : BuddyLanguage.values()) {
                List<BuddyMessageTemplate> templates = repository.findByCategoryAndLanguageAndActiveTrueOrderByIdAsc(category, language);
                assertThat(templates).as(category + " " + language).hasSizeGreaterThanOrEqualTo(2);
                assertThat(templates).allSatisfy(t -> {
                    var m = BuddyTemplateEngine.PLACEHOLDER.matcher(t.getMessageText());
                    while (m.find()) {
                        assertThat(BuddyTemplateEngine.PLACEHOLDERS).contains(m.group(1));
                    }
                });
            }
        }
    }

    @Test
    @DisplayName("the Platform Admin lists, filters, creates, reads, updates, deactivates and deletes templates, audited")
    void crud() throws Exception {
        String admin = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));

        mockMvc.perform(get(TEMPLATES).param("category", "MORNING").param("language", "HINDI").param("active", "true")
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems", greaterThanOrEqualTo(3)))
                .andExpect(jsonPath("$.data.items[*].category", everyItem(is("MORNING"))))
                .andExpect(jsonPath("$.data.items[*].language", everyItem(is("HINDI"))));

        // LIMIT_REACHED keeps this test away from the Home and log messages other tests check
        String created = mockMvc.perform(post(TEMPLATES).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\": \"LIMIT_REACHED\", \"language\": \"ENGLISH\", \"messageText\": \"  Rest now, {buddy_name} is here.  \"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.conditionKey").value("ANY"))
                .andExpect(jsonPath("$.data.active").value(true))
                .andExpect(jsonPath("$.data.messageText").value("Rest now, {buddy_name} is here."))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.data.id")).longValue();

        mockMvc.perform(get(TEMPLATES + "/{id}", id).header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.language").value("ENGLISH"));

        mockMvc.perform(put(TEMPLATES + "/{id}", id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\": \"LIMIT_REACHED\", \"language\": \"HINGLISH\", \"conditionKey\": \"ANY\", "
                                + "\"messageText\": \"Kal milte hain\", \"active\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.language").value("HINGLISH"))
                .andExpect(jsonPath("$.data.active").value(false))
                .andExpect(jsonPath("$.data.updatedAt").isNotEmpty());
        assertThat(repository.findByCategoryAndLanguageAndActiveTrueOrderByIdAsc(BuddyCategory.LIMIT_REACHED, BuddyLanguage.HINGLISH))
                .noneMatch(t -> t.getId() == id);
        String inactive = mockMvc.perform(get(TEMPLATES).param("category", "LIMIT_REACHED").param("active", "false").param("size", "100")
                        .header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat((List<Integer>) JsonPath.read(inactive, "$.data.items[*].id")).contains((int) id);

        mockMvc.perform(delete(TEMPLATES + "/{id}", id).header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(get(TEMPLATES + "/{id}", id).header("Authorization", admin))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
        mockMvc.perform(delete(TEMPLATES + "/{id}", id).header("Authorization", admin)).andExpect(status().isNotFound());

        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("BUDDY_TEMPLATE", id))
                .extracting(AuditLog::getAction)
                .containsExactly("BUDDY_TEMPLATE_CREATED", "BUDDY_TEMPLATE_UPDATED", "BUDDY_TEMPLATE_DELETED");
    }

    @Test
    @DisplayName("an update without conditionKey keeps the stored condition")
    void updateKeepsCondition() throws Exception {
        String admin = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
        String created = mockMvc.perform(post(TEMPLATES).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\": \"LIMIT_REACHED\", \"language\": \"ENGLISH\", \"conditionKey\": \"WORKOUT_DONE\", "
                                + "\"messageText\": \"See you tomorrow\", \"active\": false}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.data.id")).longValue();

        mockMvc.perform(put(TEMPLATES + "/{id}", id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\": \"LIMIT_REACHED\", \"language\": \"ENGLISH\", \"messageText\": \"See you soon\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.conditionKey").value("WORKOUT_DONE"))
                .andExpect(jsonPath("$.data.active").value(false));
        mockMvc.perform(delete(TEMPLATES + "/{id}", id).header("Authorization", admin)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("bad input: unknown placeholder, missing or unknown enum values, unknown sort, unknown id")
    void validation() throws Exception {
        String admin = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
        mockMvc.perform(post(TEMPLATES).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\": \"MORNING\", \"language\": \"ENGLISH\", \"messageText\": \"Hi {name}\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("messageText"));
        mockMvc.perform(post(TEMPLATES).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"messageText\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'category')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'language')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'messageText')]").exists());
        mockMvc.perform(post(TEMPLATES).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\": \"NOPE\", \"language\": \"ENGLISH\", \"messageText\": \"x\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(TEMPLATES).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\": \"MORNING\", \"language\": \"ENGLISH\", \"messageText\": \"%s\"}".formatted("x".repeat(501))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(TEMPLATES).param("category", "NOPE").header("Authorization", admin)).andExpect(status().isBadRequest());
        mockMvc.perform(get(TEMPLATES).param("sort", "messageText").header("Authorization", admin)).andExpect(status().isBadRequest());
        mockMvc.perform(put(TEMPLATES + "/{id}", Long.MAX_VALUE).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\": \"MORNING\", \"language\": \"ENGLISH\", \"messageText\": \"x\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("gym owner, branch admin and member get 403 on every buddy template endpoint")
    void roles() throws Exception {
        TenantFixture fx = createTenantFixture();
        long id = repository.findAll().get(0).getId();
        String body = "{\"category\": \"MORNING\", \"language\": \"ENGLISH\", \"messageText\": \"x\"}";
        for (User user : List.of(fx.gymA().owner(), fx.gymA().branch1().admin(), fx.gymA().branch1().members().get(0))) {
            String token = bearer(accessTokenFor(user));
            mockMvc.perform(get(TEMPLATES).header("Authorization", token)).andExpect(status().isForbidden());
            mockMvc.perform(get(TEMPLATES + "/{id}", id).header("Authorization", token)).andExpect(status().isForbidden());
            mockMvc.perform(post(TEMPLATES).header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
            mockMvc.perform(put(TEMPLATES + "/{id}", id).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                    .content(body)).andExpect(status().isForbidden());
            mockMvc.perform(delete(TEMPLATES + "/{id}", id).header("Authorization", token))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
        }
        assertThat(repository.findById(id)).isPresent();
    }
}
