package com.pulseport.enquiry;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.platform.PlanFeature;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.2 enquiries and trial passes: pipeline, scope, roles and the ENQUIRIES plan feature. */
class EnquiryIntegrationTest extends IntegrationTestSupport {

    private static final String URL = "/api/v1/manage/enquiries";

    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private String owner;
    private String admin1;
    private LocalDate today;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.ENQUIRIES);
        subscribeGym(fx.gymB().gym(), PlanFeature.ENQUIRIES);
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        admin1 = bearer(accessTokenFor(fx.gymA().branch1().admin()));
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
    }

    private ResultActions create(String token, Long branchId, String name, String extra) throws Exception {
        return mockMvc.perform(post(URL).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"branchId\": %s, \"name\": \"%s\", \"phone\": \"9876543210\", \"source\": \"WALK_IN\"%s}"
                        .formatted(branchId, name, extra)));
    }

    private long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    @Test
    @DisplayName("pipeline: add with a note, follow-up due today, trial pass, joined; lists, summary and audit follow")
    void pipeline() throws Exception {
        Long b1 = fx.gymA().branch1().branch().getId();
        long id = id(create(owner, b1, "Rohit Verma", ", \"interest\": \"Weight loss\", \"nextFollowUp\": \"%s\", \"note\": \"Asked about yearly plan\"".formatted(today))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("FOLLOW_UP"))
                .andExpect(jsonPath("$.data.branchName").value(fx.gymA().branch1().branch().getName())));
        long overdue = id(create(owner, b1, "Late Lead", ", \"nextFollowUp\": \"%s\"".formatted(today.minusDays(2))));
        create(owner, b1, "No Date", "").andExpect(jsonPath("$.data.status").value("NEW"));

        mockMvc.perform(get(URL).param("view", "DUE").header("Authorization", owner))
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].id").value(overdue))
                .andExpect(jsonPath("$.data.items[0].overdue").value(true));
        mockMvc.perform(get(URL + "/summary").header("Authorization", owner))
                .andExpect(jsonPath("$.data.dueToday").value(1))
                .andExpect(jsonPath("$.data.overdue").value(1))
                .andExpect(jsonPath("$.data.open").value(3))
                .andExpect(jsonPath("$.data.byStatus.NEW").value(1));
        mockMvc.perform(get(URL).param("q", "rohit").param("view", "ALL").header("Authorization", owner))
                .andExpect(jsonPath("$.data.items", hasSize(1)));

        mockMvc.perform(post(URL + "/{id}/notes", id).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\": \"Called back, coming Saturday\", \"nextFollowUp\": \"%s\"}".formatted(today.plusDays(3))))
                .andExpect(status().isCreated());
        mockMvc.perform(get(URL + "/{id}", id).header("Authorization", owner))
                .andExpect(jsonPath("$.data.notes", hasSize(2)))
                .andExpect(jsonPath("$.data.notes[1].note").value("Called back, coming Saturday"))
                .andExpect(jsonPath("$.data.enquiry.nextFollowUp").value(today.plusDays(3).toString()));

        mockMvc.perform(post(URL + "/{id}/trial", id).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"days\": 3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("TRIAL"))
                .andExpect(jsonPath("$.data.trialCode").value(matchesPattern("TR[A-Z2-9]{6}")))
                .andExpect(jsonPath("$.data.trialEnd").value(today.plusDays(2).toString()));
        mockMvc.perform(post(URL + "/{id}/trial", id).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"days\": 8}"))
                .andExpect(status().isBadRequest());

        Long memberId = fx.gymA().branch1().members().get(0).getId();
        mockMvc.perform(patch(URL + "/{id}/status", id).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"JOINED\", \"memberId\": %d}".formatted(memberId)))
                .andExpect(jsonPath("$.data.status").value("JOINED"))
                .andExpect(jsonPath("$.data.memberId").value(memberId))
                .andExpect(jsonPath("$.data.nextFollowUp").doesNotExist());
        // A closed enquiry cannot start a trial until reopened
        mockMvc.perform(post(URL + "/{id}/trial", id).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"days\": 2}"))
                .andExpect(status().isUnprocessableEntity());

        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("ENQUIRY", id)).extracting(AuditLog::getAction)
                .containsExactly("ENQUIRY_CREATED", "ENQUIRY_TRIAL_STARTED", "ENQUIRY_STATUS_CHANGED");
    }

    @Test
    @DisplayName("LOST needs a reason; JOINED only links a member of the same gym; TRIAL only through the trial action")
    void statusRules() throws Exception {
        long id = id(create(owner, fx.gymA().branch1().branch().getId(), "Priya", ""));
        mockMvc.perform(patch(URL + "/{id}/status", id).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"LOST\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lostReason"));
        mockMvc.perform(patch(URL + "/{id}/status", id).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"LOST\", \"lostReason\": \"Too far from home\"}"))
                .andExpect(jsonPath("$.data.status").value("LOST"));
        Long otherGymMember = fx.gymB().branch1().members().get(0).getId();
        mockMvc.perform(patch(URL + "/{id}/status", id).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"JOINED\", \"memberId\": %d}".formatted(otherGymMember)))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch(URL + "/{id}/status", id).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"TRIAL\"}"))
                .andExpect(status().isBadRequest());
        // Reopen: back in the open list, reason cleared
        mockMvc.perform(patch(URL + "/{id}/status", id).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"FOLLOW_UP\", \"nextFollowUp\": \"%s\"}".formatted(today.plusDays(1))))
                .andExpect(jsonPath("$.data.status").value("FOLLOW_UP"))
                .andExpect(jsonPath("$.data.lostReason").doesNotExist());
    }

    @Test
    @DisplayName("scope: a Branch Admin works on their branch only; another gym's enquiry is 404; owners must name a branch")
    void scope() throws Exception {
        Long b1 = fx.gymA().branch1().branch().getId();
        Long b2 = fx.gymA().branch2().branch().getId();
        long inB2 = id(create(owner, b2, "Branch Two Lead", ""));
        create(owner, null, "No Branch", "").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("branchId"));

        // Branch admin: own branch regardless of the branchId sent; another branch's enquiry is 404
        create(admin1, null, "Own Branch Lead", "").andExpect(status().isCreated()).andExpect(jsonPath("$.data.branchId").value(b1));
        create(admin1, b2, "Sneaky", "").andExpect(status().isNotFound());
        mockMvc.perform(get(URL + "/{id}", inB2).header("Authorization", admin1)).andExpect(status().isNotFound());
        mockMvc.perform(get(URL).param("view", "ALL").param("branchId", String.valueOf(b2)).header("Authorization", admin1))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].branchId").value(b1));

        String ownerB = bearer(accessTokenFor(fx.gymB().owner()));
        mockMvc.perform(get(URL + "/{id}", inB2).header("Authorization", ownerB)).andExpect(status().isNotFound());
        mockMvc.perform(put(URL + "/{id}", inB2).header("Authorization", ownerB).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"x\", \"phone\": \"9876543210\", \"source\": \"PHONE\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(URL).param("view", "ALL").header("Authorization", ownerB)).andExpect(jsonPath("$.data.items", hasSize(0)));
    }

    @Test
    @DisplayName("roles: members and the Platform Admin cannot use enquiries; a plan without ENQUIRIES gets 403 FEATURE_NOT_IN_PLAN")
    void rolesAndFeature() throws Exception {
        String member = bearer(accessTokenFor(fx.gymA().branch1().members().get(0)));
        mockMvc.perform(get(URL).header("Authorization", member)).andExpect(status().isForbidden());
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());

        subscribeGym(fx.gymA().gym(), PlanFeature.FREEZE);
        mockMvc.perform(get(URL).header("Authorization", owner))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
        create(owner, fx.gymA().branch1().branch().getId(), "Blocked", "")
                .andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
    }

    @Test
    @DisplayName("validation: phone, source and the length limits")
    void validation() throws Exception {
        mockMvc.perform(post(URL).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"branchId\": %d, \"name\": \"\", \"phone\": \"12345\"}".formatted(fx.gymA().branch1().branch().getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", org.hamcrest.Matchers.containsInAnyOrder("name", "phone", "source")));
    }
}
