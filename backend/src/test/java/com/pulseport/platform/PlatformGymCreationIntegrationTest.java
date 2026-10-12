package com.pulseport.platform;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.member.MemberCreationService;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Add-on: the Platform Admin adds a gym (POST /platform/gyms); the owner sets a password from the email. */
class PlatformGymCreationIntegrationTest extends IntegrationTestSupport {

    private static final String GYMS = "/api/v1/platform/gyms";

    @Autowired private AuditLogRepository auditLogRepository;

    private User platformAdmin;
    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        clearInvocations(emailService);
        platformAdmin = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);
        adminToken = accessTokenFor(platformAdmin);
    }

    private static String body(String gymName, String ownerEmail) {
        return """
                {
                  "gym": {"name": "%s", "address": "12 MG Road", "city": "Pune", "state": "Maharashtra"},
                  "firstBranch": {"name": "Main Branch", "city": "Pune"},
                  "owner": {"fullName": "Asha Kulkarni", "email": "%s", "phone": "9876543210"}
                }
                """.formatted(gymName, ownerEmail);
    }

    private ResultActions create(String token, String json) throws Exception {
        return mockMvc.perform(post(GYMS).header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    @DisplayName("creates a PENDING gym like a QR registration, emails a set-password link; owner signs in after approval")
    void createSetPasswordApproveLogin() throws Exception {
        String email = unique("owner") + "@example.com";
        String gymName = unique("Iron House");
        String response = create(adminToken, body(gymName, email))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.name").value(gymName))
                .andReturn().getResponse().getContentAsString();
        Long gymId = ((Number) JsonPath.read(response, "$.data.id")).longValue();

        Gym gym = gymRepository.findById(gymId).orElseThrow();
        assertThat(gym.getStatus()).isEqualTo(GymStatus.PENDING);
        assertThat(gym.getGymCode()).isNull();
        assertThat(branchRepository.findByGymId(gymId)).singleElement()
                .satisfies(b -> assertThat(b.getStatus()).isEqualTo(BranchStatus.INACTIVE));
        User owner = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(owner.getRole()).isEqualTo(Role.GYM_OWNER);
        assertThat(owner.getStatus()).isEqualTo("PENDING");
        assertThat(owner.getPasswordHash()).isEqualTo(MemberCreationService.NO_PASSWORD);

        List<AuditLog> audit = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("GYM", gymId);
        assertThat(audit).extracting(AuditLog::getAction).containsExactly("GYM_CREATED_BY_ADMIN");
        assertThat(audit.get(0).getActorUserId()).isEqualTo(platformAdmin.getId());

        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendOwnerSetPasswordLink(eq(email), eq("Asha Kulkarni"), eq(gymName), link.capture());
        String token = link.getValue().substring(link.getValue().indexOf("token=") + 6);
        mockMvc.perform(post("/api/v1/auth/set-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"password\":\"%s\"}".formatted(token, PASSWORD)))
                .andExpect(status().isOk());

        // Still pending: the existing approval is the single place to activate the gym
        login(email, PASSWORD).andExpect(jsonPath("$.errorCode").value("ACCOUNT_PENDING"));

        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(3).build());
        mockMvc.perform(patch(GYMS + "/{id}/approve", gymId).header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"planId\": %d, \"startDate\": \"%s\"}".formatted(plan.getId(), java.time.LocalDate.now())))
                .andExpect(status().isOk());
        login(email, PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.data.accessToken").exists());
    }

    @Test
    @DisplayName("duplicate owner email is DUPLICATE on owner.email; nothing is created or emailed")
    void duplicateEmail() throws Exception {
        String email = unique("owner") + "@example.com";
        registerGym(unique("Gym"), email).andExpect(status().isCreated());
        create(adminToken, body(unique("Gym"), email.toUpperCase()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("owner.email"));
        verify(emailService, never()).sendOwnerSetPasswordLink(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("same validation as the registration; a password is not accepted as a field")
    void validation() throws Exception {
        create(adminToken, """
                {"gym": {"name": "", "city": "Pune", "state": "MH"}, "firstBranch": {"name": "Main", "city": "Pune"},
                 "owner": {"fullName": "Asha", "email": "bad", "phone": "123"}}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("only the Platform Admin may add gyms")
    void roleMatrix() throws Exception {
        TenantFixture fx = createTenantFixture();
        for (User user : List.of(fx.gymA().owner(), fx.gymA().branch1().admin(), fx.gymA().branch1().members().get(0))) {
            create(accessTokenFor(user), body(unique("Gym"), unique("o") + "@example.com")).andExpect(status().isForbidden());
        }
        mockMvc.perform(post(GYMS).contentType(MediaType.APPLICATION_JSON).content(body(unique("Gym"), unique("o") + "@example.com")))
                .andExpect(status().isUnauthorized());
    }
}
