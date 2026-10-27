package com.pulseport.gym;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Round 2 (D80): Branch Admins get a staff ID from the branch code, may have no email, sign in with the ID; reset shows the password once. */
class StaffIdLoginIntegrationTest extends IntegrationTestSupport {

    @Autowired private AuditLogRepository auditLogRepository;

    @Test
    @DisplayName("staff IDs count up per branch; sign-in by staff ID; a reset password is returned once and the old one stops working")
    void staffIds() throws Exception {
        TenantFixture fx = createTenantFixture();
        Branch branch = fx.gymA().branch2().branch();
        String prefix = (branch.getBranchCode() != null ? branch.getBranchCode() : "B" + branch.getId()).toUpperCase(Locale.ROOT) + "-M";
        String owner = bearer(accessTokenFor(fx.gymA().owner()));

        String first = mockMvc.perform(post("/api/v1/owner/branch-admins").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"Desk One\", \"branchId\": %d}".formatted(branch.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email").value(nullValue()))
                .andExpect(jsonPath("$.data.temporaryPassword").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String staffCode = JsonPath.read(first, "$.data.staffCode");
        String password = JsonPath.read(first, "$.data.temporaryPassword");
        long id = ((Number) JsonPath.read(first, "$.data.id")).longValue();
        assertThat(staffCode).startsWith(prefix);
        int n = Integer.parseInt(staffCode.substring(prefix.length()));

        String second = mockMvc.perform(post("/api/v1/owner/branch-admins").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"Desk Two\", \"email\": \"\", \"branchId\": %d}".formatted(branch.getId())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(second, "$.data.staffCode")).isEqualTo(prefix + (n + 1));

        // Sign-in with the staff ID, any case
        login(staffCode.toLowerCase(Locale.ROOT), password).andExpect(status().isOk());

        // The list never shows a password
        mockMvc.perform(get("/api/v1/owner/branch-admins/{id}", id).header("Authorization", owner))
                .andExpect(jsonPath("$.data.staffCode").value(staffCode))
                .andExpect(jsonPath("$.data.temporaryPassword").value(nullValue()));

        String reset = mockMvc.perform(post("/api/v1/owner/branch-admins/{id}/reset-password", id).header("Authorization", owner))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String newPassword = JsonPath.read(reset, "$.data.temporaryPassword");
        assertThat(newPassword).isNotBlank().isNotEqualTo(password);
        login(staffCode, password).andExpect(status().isUnauthorized());
        login(staffCode, newPassword).andExpect(status().isOk());
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "BRANCH_ADMIN_PASSWORD_RESET".equals(a.getAction())
                && Long.valueOf(id).equals(a.getTargetId()));
    }
}
