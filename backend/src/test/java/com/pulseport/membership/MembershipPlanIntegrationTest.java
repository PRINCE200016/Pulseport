package com.pulseport.membership;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M2.2 membership plans: BR-10 validation, owner-only management, branch-scoped reads. */
class MembershipPlanIntegrationTest extends IntegrationTestSupport {

    private static final String OWNER_PLANS = "/api/v1/owner/membership-plans";
    private static final String MANAGE_PLANS = "/api/v1/manage/membership-plans";

    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private String ownerA;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        ownerA = accessTokenFor(fx.gymA().owner());
    }

    private ResultActions create(String token, String name, String accessType, Long branchId) throws Exception {
        return mockMvc.perform(post(OWNER_PLANS).header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"%s\", \"accessType\": \"%s\", \"branchId\": %s, \"durationDays\": 90, \"price\": 4500.00}"
                        .formatted(name, accessType, branchId)));
    }

    private Long createdId(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    @Test
    @DisplayName("owner creates single-branch and all-branch plans; the plan is audited")
    void createBothKinds() throws Exception {
        Branch branch1 = fx.gymA().branch1().branch();
        Long single = createdId(create(ownerA, "3 Month Gold", "SINGLE_BRANCH", branch1.getId())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accessType").value("SINGLE_BRANCH"))
                .andExpect(jsonPath("$.data.branchId").value(branch1.getId()))
                .andExpect(jsonPath("$.data.branchName").value(branch1.getName()))
                .andExpect(jsonPath("$.data.durationDays").value(90))
                .andExpect(jsonPath("$.data.price").value(4500.00))
                .andExpect(jsonPath("$.data.active").value(true)));
        create(ownerA, "Annual All Access", "ALL_BRANCHES", null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.branchId").doesNotExist())
                .andExpect(jsonPath("$.data.gymId").value(fx.gymA().gym().getId()));

        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("MEMBERSHIP_PLAN", single))
                .extracting(AuditLog::getAction).containsExactly("MEMBERSHIP_PLAN_CREATED");
    }

    @Test
    @DisplayName("BR-10 validation: branch required for single-branch, forbidden for all-branches, must be own and active")
    void accessValidation() throws Exception {
        create(ownerA, "No Branch", "SINGLE_BRANCH", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("branchId"));
        create(ownerA, "Has Branch", "ALL_BRANCHES", fx.gymA().branch1().branch().getId())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("branchId"));
        create(ownerA, "Foreign", "SINGLE_BRANCH", fx.gymB().branch1().branch().getId())
                .andExpect(status().isNotFound());
        Branch closed = fx.gymA().branch2().branch();
        closed.setStatus(BranchStatus.INACTIVE);
        branchRepository.save(closed);
        create(ownerA, "Closed", "SINGLE_BRANCH", closed.getId())
                .andExpect(status().isBadRequest());

        mockMvc.perform(post(OWNER_PLANS).header("Authorization", bearer(ownerA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"\", \"accessType\": \"EVERYWHERE\", \"durationDays\": 0, \"price\": -1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(OWNER_PLANS).header("Authorization", bearer(ownerA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"\", \"accessType\": \"ALL_BRANCHES\", \"durationDays\": 0, \"price\": -1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'name')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'durationDays')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'price')]").exists());
    }

    @Test
    @DisplayName("names are unique per scope, case-insensitively; the same name may exist at another branch")
    void uniqueNames() throws Exception {
        Long b1 = fx.gymA().branch1().branch().getId();
        create(ownerA, "Monthly", "SINGLE_BRANCH", b1).andExpect(status().isCreated());
        create(ownerA, "MONTHLY", "SINGLE_BRANCH", b1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE"));
        create(ownerA, "Monthly", "SINGLE_BRANCH", fx.gymA().branch2().branch().getId()).andExpect(status().isCreated());
        create(ownerA, "Monthly", "ALL_BRANCHES", null).andExpect(status().isCreated());
        // Another gym is independent
        create(accessTokenFor(fx.gymB().owner()), "Monthly", "ALL_BRANCHES", null).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("update changes name, duration and price; status toggles; another gym's plan is 404")
    void updateAndStatus() throws Exception {
        Long id = createdId(create(ownerA, "Quarterly", "ALL_BRANCHES", null));
        mockMvc.perform(put(OWNER_PLANS + "/{id}", id).header("Authorization", bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Quarterly Plus\", \"durationDays\": 92, \"price\": 5000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Quarterly Plus"))
                .andExpect(jsonPath("$.data.durationDays").value(92))
                .andExpect(jsonPath("$.data.accessType").value("ALL_BRANCHES"));
        mockMvc.perform(patch(OWNER_PLANS + "/{id}/status", id).header("Authorization", bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));
        mockMvc.perform(get(OWNER_PLANS).param("active", "false").header("Authorization", bearer(ownerA)))
                .andExpect(jsonPath("$.data.items", hasSize(1)));

        String ownerB = accessTokenFor(fx.gymB().owner());
        mockMvc.perform(put(OWNER_PLANS + "/{id}", id).header("Authorization", bearer(ownerB))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Hijack\", \"durationDays\": 1, \"price\": 1}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch(OWNER_PLANS + "/{id}/status", id).header("Authorization", bearer(ownerB))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\": true}"))
                .andExpect(status().isNotFound());
        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("MEMBERSHIP_PLAN", id))
                .extracting(AuditLog::getAction)
                .containsExactly("MEMBERSHIP_PLAN_CREATED", "MEMBERSHIP_PLAN_UPDATED", "MEMBERSHIP_PLAN_STATUS_CHANGED");
    }

    @Test
    @DisplayName("benefits (D47): saved trimmed without blanks or repeats, replaced on update, read by staff")
    void benefits() throws Exception {
        String body = mockMvc.perform(post(OWNER_PLANS).header("Authorization", bearer(ownerA)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Gold 6 Months", "accessType": "ALL_BRANCHES", "durationDays": 180, "price": 7500,
                                 "description": "  Our most popular plan  ",
                                 "benefits": [" Locker ", "", "Steam and sauna", "locker", "2 personal training   sessions"]}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.description").value("Our most popular plan"))
                .andExpect(jsonPath("$.data.benefits", contains("Locker", "Steam and sauna", "2 personal training sessions")))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.data.id")).longValue();

        mockMvc.perform(put(OWNER_PLANS + "/{id}", id).header("Authorization", bearer(ownerA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Gold 6 Months\", \"durationDays\": 180, \"price\": 7500, \"description\": \" \", \"benefits\": [\"Diet plan\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.description").doesNotExist())
                .andExpect(jsonPath("$.data.benefits", contains("Diet plan")));

        // Older clients send no benefits: the plan gets an empty list, never null
        create(ownerA, "Plain", "ALL_BRANCHES", null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.benefits", hasSize(0)));

        String admin = accessTokenFor(fx.gymA().branch1().admin());
        mockMvc.perform(get(MANAGE_PLANS).header("Authorization", bearer(admin)))
                .andExpect(jsonPath("$.data.items[?(@.name == 'Gold 6 Months')].benefits[0]", hasItem("Diet plan")));
    }

    @Test
    @DisplayName("benefits validation: at most 12 lines of at most 80 characters, description at most 200")
    void benefitsValidation() throws Exception {
        String thirteen = String.join(",", Collections.nCopies(13, "\"Benefit\""));
        mockMvc.perform(post(OWNER_PLANS).header("Authorization", bearer(ownerA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Too many\", \"accessType\": \"ALL_BRANCHES\", \"durationDays\": 30, \"price\": 1,"
                                + " \"description\": \"" + "d".repeat(201) + "\", \"benefits\": [" + thirteen + "]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("benefits")))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("description")));
        mockMvc.perform(post(OWNER_PLANS).header("Authorization", bearer(ownerA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Too long\", \"accessType\": \"ALL_BRANCHES\", \"durationDays\": 30, \"price\": 1,"
                                + " \"benefits\": [\"" + "x".repeat(81) + "\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field", startsWith("benefits")));
    }

    @Test
    @DisplayName("Branch Admin reads own-branch and all-branch plans only, whatever branchId is passed")
    void branchAdminReadScope() throws Exception {
        Long b1 = fx.gymA().branch1().branch().getId();
        Long b2 = fx.gymA().branch2().branch().getId();
        create(ownerA, "B1 Monthly", "SINGLE_BRANCH", b1);
        create(ownerA, "B2 Monthly", "SINGLE_BRANCH", b2);
        create(ownerA, "All Access", "ALL_BRANCHES", null);
        create(accessTokenFor(fx.gymB().owner()), "Other Gym Plan", "ALL_BRANCHES", null);

        String admin1 = accessTokenFor(fx.gymA().branch1().admin());
        mockMvc.perform(get(MANAGE_PLANS).header("Authorization", bearer(admin1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].name", containsInAnyOrder("B1 Monthly", "All Access")));
        mockMvc.perform(get(MANAGE_PLANS).param("branchId", String.valueOf(b2)).header("Authorization", bearer(admin1)))
                .andExpect(jsonPath("$.data.items[*].name", containsInAnyOrder("All Access")));

        // The owner sees every plan of the gym, or those valid at one branch
        mockMvc.perform(get(MANAGE_PLANS).header("Authorization", bearer(ownerA)))
                .andExpect(jsonPath("$.data.items[*].name", containsInAnyOrder("B1 Monthly", "B2 Monthly", "All Access")));
        mockMvc.perform(get(OWNER_PLANS).param("branchId", String.valueOf(b2)).header("Authorization", bearer(ownerA)))
                .andExpect(jsonPath("$.data.items[*].name", containsInAnyOrder("B2 Monthly", "All Access")));
        mockMvc.perform(get(OWNER_PLANS).param("accessType", "SINGLE_BRANCH").header("Authorization", bearer(ownerA)))
                .andExpect(jsonPath("$.data.items", hasSize(2)));
    }

    @Test
    @DisplayName("only the Gym Owner may manage plans; members and the Platform Admin cannot read /manage plans")
    void roles() throws Exception {
        String admin = accessTokenFor(fx.gymA().branch1().admin());
        create(admin, "Nope", "ALL_BRANCHES", null).andExpect(status().isForbidden());
        mockMvc.perform(get(OWNER_PLANS).header("Authorization", bearer(admin))).andExpect(status().isForbidden());

        for (User user : List.of(fx.gymA().branch1().members().get(0), createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))) {
            String token = accessTokenFor(user);
            mockMvc.perform(get(MANAGE_PLANS).header("Authorization", bearer(token))).andExpect(status().isForbidden());
            create(token, "Nope", "ALL_BRANCHES", null).andExpect(status().isForbidden());
        }
    }
}
