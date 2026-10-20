package com.pulseport.platform;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SubscriptionPlanIntegrationTest extends IntegrationTestSupport {

    private static final String PLANS = "/api/v1/platform/subscription-plans";

    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;

    private String adminToken;

    @BeforeEach
    void admin() throws Exception {
        adminToken = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
    }

    @Test
    @DisplayName("create returns 201 with all fields and writes PLAN_CREATED audit")
    void create() throws Exception {
        String name = unique("Pro Monthly");
        String body = createPlan(name, "MONTHLY", "1499.00", 3, 300)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value(name))
                .andExpect(jsonPath("$.data.billingCycle").value("MONTHLY"))
                .andExpect(jsonPath("$.data.price").value(1499.00))
                .andExpect(jsonPath("$.data.maxBranches").value(3))
                .andExpect(jsonPath("$.data.maxMembers").value(300))
                .andExpect(jsonPath("$.data.aiBuddyEnabled").value(true))
                .andExpect(jsonPath("$.data.active").value(true))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.data.id")).longValue();

        AuditLog audit = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("SUBSCRIPTION_PLAN", id).get(0);
        assertThat(audit.getAction()).isEqualTo("PLAN_CREATED");
        assertThat(audit.getDetails()).containsEntry("name", name).containsEntry("billingCycle", "MONTHLY");
    }

    @Test
    @DisplayName("validation: missing fields, out-of-range numbers, unknown billing cycle -> 400")
    void validation() throws Exception {
        mockMvc.perform(post(PLANS).header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"\", \"price\": -1, \"maxBranches\": 0, \"maxMembers\": 0, \"aiDailyLimitPerMember\": -5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field").value(org.hamcrest.Matchers.containsInAnyOrder(
                        "name", "billingCycle", "price", "maxBranches", "maxMembers", "aiBuddyEnabled", "aiDailyLimitPerMember")));

        createPlan(unique("Weekly"), "WEEKLY", "10.00", 1, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("plan names are unique, ignoring case -> 409 DUPLICATE")
    void duplicateName() throws Exception {
        String name = unique("Basic");
        createPlan(name, "MONTHLY", "499.00", 1, null).andExpect(status().isCreated());
        createPlan(name.toUpperCase(), "YEARLY", "4999.00", 1, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE"));
    }

    @Test
    @DisplayName("list is paginated, filterable by active, capped at 100 per page; unknown sort -> 400")
    void list() throws Exception {
        long inactiveId = idOf(createPlan(unique("Old"), "YEARLY", "999.00", 1, null));
        setActive(inactiveId, false);
        createPlan(unique("Current"), "MONTHLY", "999.00", 1, null);

        mockMvc.perform(get(PLANS).param("size", "1").header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.size").value(1))
                .andExpect(jsonPath("$.data.totalItems").isNumber());
        mockMvc.perform(get(PLANS).param("active", "false").param("size", "100").header("Authorization", adminToken))
                .andExpect(jsonPath("$.data.items[*].active", everyItem(is(false))))
                .andExpect(jsonPath("$.data.items[*].id", hasItem((int) inactiveId)));
        mockMvc.perform(get(PLANS).param("size", "500").header("Authorization", adminToken))
                .andExpect(jsonPath("$.data.size").value(100));
        mockMvc.perform(get(PLANS).param("sort", "noSuchField").header("Authorization", adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("sort"));
    }

    @Test
    @DisplayName("update changes the plan and is audited; unknown plan -> 404")
    void update() throws Exception {
        long id = idOf(createPlan(unique("Starter"), "MONTHLY", "299.00", 1, 100));
        String newName = unique("Starter Plus");

        updatePlan(id, newName, "YEARLY", "2999.00", 2, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value(newName))
                .andExpect(jsonPath("$.data.billingCycle").value("YEARLY"))
                .andExpect(jsonPath("$.data.maxMembers").doesNotExist());
        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("SUBSCRIPTION_PLAN", id))
                .extracting(AuditLog::getAction).containsExactly("PLAN_CREATED", "PLAN_UPDATED");

        updatePlan(Long.MAX_VALUE, unique("x"), "MONTHLY", "1.00", 1, null).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("maxBranches cannot drop below the active branches of a gym currently on the plan -> 422")
    void cannotLowerBranchLimitBelowUsage() throws Exception {
        String name = unique("Chain");
        long planId = idOf(createPlan(name, "YEARLY", "9999.00", 5, null));
        Gym gym = createGym(GymStatus.ACTIVE);
        for (int i = 0; i < 3; i++) {
            var branch = createBranch(gym);
            branch.setStatus(BranchStatus.ACTIVE);
            branchRepository.save(branch);
        }
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(planId)
                .startDate(LocalDate.now().minusDays(10)).endDate(LocalDate.now().plusDays(300))
                .graceEndDate(LocalDate.now().plusDays(307)).build());

        updatePlan(planId, name, "YEARLY", "9999.00", 2, null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("PLAN_LIMIT_REACHED"));
        updatePlan(planId, name, "YEARLY", "9999.00", 3, null).andExpect(status().isOk());
    }

    @Test
    @DisplayName("deactivated plan disappears from the public list and cannot be assigned")
    void deactivate() throws Exception {
        String name = unique("Promo");
        long id = idOf(createPlan(name, "MONTHLY", "99.00", 1, null));

        setActive(id, false)
                .andExpect(jsonPath("$.data.active").value(false))
                .andExpect(jsonPath("$.message").value("Plan deactivated"));
        mockMvc.perform(get("/api/v1/public/subscription-plans"))
                .andExpect(jsonPath("$.data[*].name", not(hasItem(name))));

        String email = unique("owner") + "@example.com";
        registerGym(unique("Gym"), email).andExpect(status().isCreated());
        Long gymId = userRepository.findByEmailIgnoreCase(email).orElseThrow().getGymId();
        mockMvc.perform(patch("/api/v1/platform/gyms/{id}/approve", gymId).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\": %d, \"startDate\": \"2026-11-01\"}".formatted(id)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("planId"));

        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("SUBSCRIPTION_PLAN", id))
                .extracting(AuditLog::getAction).contains("PLAN_STATUS_CHANGED");
    }

    @Test
    @DisplayName("benefits (D47): cleaned on save, shown on the public pricing and on the owner's subscription")
    void benefits() throws Exception {
        String name = unique("Growth");
        String json = """
                {"name": "%s", "billingCycle": "MONTHLY", "price": 1999, "maxBranches": 2, "maxMembers": 400,
                 "aiBuddyEnabled": true, "aiDailyLimitPerMember": 20, "description": " For growing gyms ",
                 "benefits": ["Priority support", " ", "Custom gym page", "priority SUPPORT"]}""".formatted(name);
        long id = idOf(mockMvc.perform(post(PLANS).header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.description").value("For growing gyms"))
                .andExpect(jsonPath("$.data.benefits", contains("Priority support", "Custom gym page"))));

        mockMvc.perform(get("/api/v1/public/subscription-plans"))
                .andExpect(jsonPath("$.data[?(@.name == '%s')].benefits[1]".formatted(name), hasItem("Custom gym page")))
                .andExpect(jsonPath("$.data[?(@.name == '%s')].description".formatted(name), hasItem("For growing gyms")));

        String email = unique("owner") + "@example.com";
        registerGym(unique("Gym"), email).andExpect(status().isCreated());
        var owner = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        mockMvc.perform(patch("/api/v1/platform/gyms/{id}/approve", owner.getGymId()).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\": %d, \"startDate\": \"%s\"}".formatted(id, LocalDate.now())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/owner/subscription").header("Authorization", bearer(accessTokenFor(owner))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plan.description").value("For growing gyms"))
                .andExpect(jsonPath("$.data.plan.benefits", contains("Priority support", "Custom gym page")));

        mockMvc.perform(put(PLANS + "/{id}", id).header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content(json.replace("\"Custom gym page\"", "\"" + "x".repeat(81) + "\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field", startsWith("benefits")));
    }

    @Test
    @DisplayName("only the Platform Admin can manage plans")
    void roles() throws Exception {
        Gym gym = createGym(GymStatus.ACTIVE);
        String ownerToken = bearer(accessTokenFor(createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null)));

        mockMvc.perform(get(PLANS).header("Authorization", ownerToken)).andExpect(status().isForbidden());
        mockMvc.perform(post(PLANS).header("Authorization", ownerToken).contentType(MediaType.APPLICATION_JSON)
                .content(planJson("x", "MONTHLY", "1.00", 1, null))).andExpect(status().isForbidden());
        mockMvc.perform(get(PLANS)).andExpect(status().isUnauthorized());
    }

    // ── helpers ───────────────────────────────────────────────────────────────────

    private static String planJson(String name, String cycle, String price, int maxBranches, Integer maxMembers) {
        return """
                {"name": "%s", "billingCycle": "%s", "price": %s, "maxBranches": %d, "maxMembers": %s,
                 "aiBuddyEnabled": true, "aiDailyLimitPerMember": 20}
                """.formatted(name, cycle, price, maxBranches, maxMembers == null ? "null" : maxMembers.toString());
    }

    private ResultActions createPlan(String name, String cycle, String price, int maxBranches, Integer maxMembers) throws Exception {
        return mockMvc.perform(post(PLANS).header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
                .content(planJson(name, cycle, price, maxBranches, maxMembers)));
    }

    private ResultActions updatePlan(long id, String name, String cycle, String price, int maxBranches, Integer maxMembers) throws Exception {
        return mockMvc.perform(put(PLANS + "/{id}", id).header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(planJson(name, cycle, price, maxBranches, maxMembers)));
    }

    private ResultActions setActive(long id, boolean active) throws Exception {
        return mockMvc.perform(patch(PLANS + "/{id}/status", id).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\": " + active + "}"))
                .andExpect(status().isOk());
    }

    private static long idOf(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id")).longValue();
    }
}
