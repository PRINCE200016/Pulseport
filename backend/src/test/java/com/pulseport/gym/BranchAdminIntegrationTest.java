package com.pulseport.gym;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.endsWith;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M2.1 Branch Admin accounts: temporary passwords, immediate lockout, tenant isolation and roles. */
class BranchAdminIntegrationTest extends IntegrationTestSupport {

    private static final String ADMINS = "/api/v1/owner/branch-admins";

    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private String ownerA;

    @BeforeEach
    void setUp() throws Exception {
        clearInvocations(emailService);
        fx = createTenantFixture();
        ownerA = accessTokenFor(fx.gymA().owner());
    }

    private ResultActions create(String token, String email, Long branchId) throws Exception {
        return mockMvc.perform(post(ADMINS).header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\": \"Ravi Patil\", \"email\": \"%s\", \"phone\": \"9123456780\", \"branchId\": %d}"
                        .formatted(email, branchId)));
    }

    private ResultActions update(Long id, Long branchId) throws Exception {
        return mockMvc.perform(put(ADMINS + "/{id}", id).header("Authorization", bearer(ownerA))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\": \"Ravi P\", \"phone\": null, \"branchId\": %d}".formatted(branchId)));
    }

    private ResultActions changeStatus(Long id, String status) throws Exception {
        return mockMvc.perform(patch(ADMINS + "/{id}/status", id).header("Authorization", bearer(ownerA))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"" + status + "\"}"));
    }

    /** The temporary password the service handed to the (mocked) email service after commit. */
    private String emailedPassword(String email, boolean reset) {
        ArgumentCaptor<String> password = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendBranchAdminCredentials(eq(email), anyString(), anyString(), anyString(),
                endsWith("/login"), password.capture(), eq(reset));
        clearInvocations(emailService);
        return password.getValue();
    }

    @Test
    @DisplayName("create: the admin gets an emailed temporary password and must change it; the password is never audited")
    void createAndFirstSignIn() throws Exception {
        Long branchId = fx.gymA().branch1().branch().getId();
        String email = unique("ravi") + "@example.com";
        String body = create(ownerA, email.toUpperCase(), branchId)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.branchId").value(branchId))
                .andExpect(jsonPath("$.data.branchName").value(fx.gymA().branch1().branch().getName()))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.mustChangePassword").value(true))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        Long id = ((Number) JsonPath.read(body, "$.data.id")).longValue();

        String temporary = emailedPassword(email, false);
        assertThat(temporary).hasSize(12).matches(".*[A-Z].*").matches(".*[a-z].*").matches(".*\\d.*");

        User saved = userRepository.findById(id).orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.BRANCH_ADMIN);
        assertThat(saved.getGymId()).isEqualTo(fx.gymA().gym().getId());
        assertThat(saved.getApprovedBy()).isEqualTo(fx.gymA().owner().getId());

        login(email, temporary)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mustChangePassword").value(true))
                .andExpect(jsonPath("$.data.user.branchId").value(branchId));

        List<AuditLog> audit = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("USER", id);
        assertThat(audit).extracting(AuditLog::getAction).containsExactly("BRANCH_ADMIN_CREATED");
        assertThat(String.valueOf(audit.get(0).getDetails())).doesNotContain(temporary);
    }

    @Test
    @DisplayName("create: duplicate email, another gym's branch and an inactive branch are rejected without email")
    void createRejections() throws Exception {
        String taken = fx.gymA().branch1().members().get(0).getEmail().toUpperCase();
        create(ownerA, taken, fx.gymA().branch1().branch().getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));

        create(ownerA, unique("x") + "@example.com", fx.gymB().branch1().branch().getId())
                .andExpect(status().isNotFound());

        Branch closed = fx.gymA().branch2().branch();
        closed.setStatus(BranchStatus.INACTIVE);
        branchRepository.save(closed);
        create(ownerA, unique("y") + "@example.com", closed.getId())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("branchId"));

        verify(emailService, never()).sendBranchAdminCredentials(any(), any(), any(), any(), any(), any(), anyBoolean());
    }

    @Test
    @DisplayName("list shows only the caller's gym admins, with branch and status filters")
    void listIsTenantScoped() throws Exception {
        mockMvc.perform(get(ADMINS).header("Authorization", bearer(ownerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].id").value(fx.gymA().branch1().admin().getId()))
                .andExpect(jsonPath("$.data.items[1].id").value(fx.gymA().branch2().admin().getId()));

        mockMvc.perform(get(ADMINS).param("branchId", String.valueOf(fx.gymA().branch2().branch().getId()))
                        .header("Authorization", bearer(ownerA)))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].branchCode").hasJsonPath());

        // Another gym's branch id as a filter never widens the scope
        mockMvc.perform(get(ADMINS).param("branchId", String.valueOf(fx.gymB().branch1().branch().getId()))
                        .header("Authorization", bearer(ownerA)))
                .andExpect(jsonPath("$.data.items", hasSize(0)));

        // Sorting by sensitive fields is refused
        mockMvc.perform(get(ADMINS).param("sort", "passwordHash,asc").header("Authorization", bearer(ownerA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("sort"));
        mockMvc.perform(get(ADMINS).param("sort", "fullName,desc").header("Authorization", bearer(ownerA)))
                .andExpect(status().isOk());

        changeStatus(fx.gymA().branch1().admin().getId(), "INACTIVE").andExpect(status().isOk());
        mockMvc.perform(get(ADMINS).param("status", "INACTIVE").header("Authorization", bearer(ownerA)))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].status").value("INACTIVE"));
    }

    @Test
    @DisplayName("disabling locks the admin out at once and revokes sessions; enabling restores sign-in")
    void disableAndEnable() throws Exception {
        User admin = fx.gymA().branch1().admin();
        var loginResponse = login(admin.getEmail(), PASSWORD).andReturn().getResponse();
        String token = JsonPath.read(loginResponse.getContentAsString(), "$.data.accessToken");
        Cookie refresh = loginResponse.getCookie("refreshToken");

        changeStatus(admin.getId(), "INACTIVE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_INACTIVE"));
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh))
                .andExpect(status().isUnauthorized());
        login(admin.getEmail(), PASSWORD).andExpect(jsonPath("$.errorCode").value("ACCOUNT_INACTIVE"));
        changeStatus(admin.getId(), "INACTIVE")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));

        changeStatus(admin.getId(), "ACTIVE").andExpect(status().isOk());
        login(admin.getEmail(), PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("moving an admin to another branch ends old sessions; the next sign-in carries the new branch")
    void moveToAnotherBranch() throws Exception {
        User admin = fx.gymA().branch1().admin();
        String token = accessTokenFor(admin);
        Long target = fx.gymA().branch2().branch().getId();

        update(admin.getId(), target)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branchId").value(target))
                .andExpect(jsonPath("$.data.fullName").value("Ravi P"));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"));
        login(admin.getEmail(), PASSWORD).andExpect(jsonPath("$.data.user.branchId").value(target));

        // Same branch: details change, sessions stay valid
        String fresh = accessTokenFor(admin);
        update(admin.getId(), target).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(fresh))).andExpect(status().isOk());

        update(admin.getId(), fx.gymB().branch1().branch().getId()).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("password reset ends old sessions and emails a new temporary password")
    void resetPassword() throws Exception {
        User admin = fx.gymA().branch1().admin();
        String token = accessTokenFor(admin);

        mockMvc.perform(post(ADMINS + "/{id}/reset-password", admin.getId()).header("Authorization", bearer(ownerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mustChangePassword").value(true));
        String temporary = emailedPassword(admin.getEmail(), true);

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"));
        login(admin.getEmail(), PASSWORD).andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
        login(admin.getEmail(), temporary)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mustChangePassword").value(true));

        changeStatus(admin.getId(), "INACTIVE").andExpect(status().isOk());
        mockMvc.perform(post(ADMINS + "/{id}/reset-password", admin.getId()).header("Authorization", bearer(ownerA)))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("another gym's admin, or a non-admin user, is 404 for every operation")
    void tenantIsolation() throws Exception {
        for (Long id : List.of(fx.gymB().branch1().admin().getId(), fx.gymA().branch1().members().get(0).getId(),
                fx.gymA().owner().getId())) {
            mockMvc.perform(get(ADMINS + "/{id}", id).header("Authorization", bearer(ownerA))).andExpect(status().isNotFound());
            update(id, fx.gymA().branch1().branch().getId()).andExpect(status().isNotFound());
            changeStatus(id, "INACTIVE").andExpect(status().isNotFound());
            mockMvc.perform(post(ADMINS + "/{id}/reset-password", id).header("Authorization", bearer(ownerA)))
                    .andExpect(status().isNotFound());
        }
        assertThat(userRepository.findById(fx.gymB().branch1().admin().getId()).orElseThrow().getStatus()).isEqualTo("ACTIVE");
        verify(emailService, never()).sendBranchAdminCredentials(any(), any(), any(), any(), any(), any(), anyBoolean());
    }

    @Test
    @DisplayName("invalid input is rejected; only the Gym Owner may use /owner/branch-admins")
    void validationAndRoles() throws Exception {
        mockMvc.perform(post(ADMINS).header("Authorization", bearer(ownerA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"\", \"email\": \"not-an-email\", \"phone\": \"42\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'fullName')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'email')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'phone')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'branchId')]").exists());

        for (User user : List.of(fx.gymA().branch1().admin(), fx.gymA().branch1().members().get(0),
                createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))) {
            String token = accessTokenFor(user);
            mockMvc.perform(get(ADMINS).header("Authorization", bearer(token))).andExpect(status().isForbidden());
            create(token, unique("z") + "@example.com", fx.gymA().branch1().branch().getId())
                    .andExpect(status().isForbidden());
        }
    }
}
