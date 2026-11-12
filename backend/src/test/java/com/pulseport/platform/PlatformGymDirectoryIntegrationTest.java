package com.pulseport.platform;

import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.gym.Gym;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** D96: the Platform Admin gym directory (counts only, branch admins, join link and QR), read only and platform only. */
class PlatformGymDirectoryIntegrationTest extends IntegrationTestSupport {

    @Test
    @DisplayName("list counts and search by city; detail branches with admins, member counts and the join link; QR and poster")
    void directory() throws Exception {
        TenantFixture fx = createTenantFixture();
        Gym gym = fx.gymA().gym();
        gym.setCity(unique("Nashik"));
        gymRepository.save(gym);
        Branch b1 = fx.gymA().branch1().branch();
        b1.setGeofenceEnabled(true);
        b1.setLatitude(new java.math.BigDecimal("20.0"));
        b1.setLongitude(new java.math.BigDecimal("73.8"));
        branchRepository.save(b1);
        User pending = createUser(Role.MEMBER, gym.getId(), b1.getId(), "PENDING", null);
        String admin = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));

        mockMvc.perform(get("/api/v1/platform/gyms").param("search", gym.getCity().toLowerCase()).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].branchCount").value(2))
                .andExpect(jsonPath("$.data.items[0].activeMembers").value(6))
                .andExpect(jsonPath("$.data.items[0].totalMembers").value(7))
                .andExpect(jsonPath("$.data.items[0].subscriptionStatus").exists());

        String detail = mockMvc.perform(get("/api/v1/platform/gyms/{id}", gym.getId()).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branches", hasSize(2)))
                .andExpect(jsonPath("$.data.branches[0].id").value(b1.getId()))
                .andExpect(jsonPath("$.data.branches[0].geofenceEnabled").value(true))
                .andExpect(jsonPath("$.data.branches[0].activeMembers").value(3))
                .andExpect(jsonPath("$.data.branches[0].pendingMembers").value(1))
                .andExpect(jsonPath("$.data.branches[0].totalMembers").value(4))
                .andExpect(jsonPath("$.data.branches[0].joinUrl").value(containsString(b1.getMemberQrToken())))
                .andExpect(jsonPath("$.data.branches[0].admins", hasSize(1)))
                .andExpect(jsonPath("$.data.branches[0].admins[0].fullName").value(fx.gymA().branch1().admin().getFullName()))
                .andExpect(jsonPath("$.data.branches[1].admins[0].id").value(fx.gymA().branch2().admin().getId()))
                .andReturn().getResponse().getContentAsString();
        for (User m : fx.gymA().branch1().members()) {
            assertThat(detail).doesNotContain(m.getEmail()).doesNotContain(m.getFullName());
        }
        assertThat(detail).doesNotContain(pending.getEmail());

        MockHttpServletResponse png = mockMvc.perform(get("/api/v1/platform/gyms/{g}/branches/{b}/join-qr", gym.getId(), b1.getId())
                .header("Authorization", admin)).andExpect(status().isOk()).andReturn().getResponse();
        assertThat(png.getContentType()).isEqualTo("image/png");
        assertThat(png.getContentAsByteArray()).isNotEmpty();
        MockHttpServletResponse pdf = mockMvc.perform(get("/api/v1/platform/gyms/{g}/branches/{b}/join-qr-poster", gym.getId(), b1.getId())
                .header("Authorization", admin)).andExpect(status().isOk()).andReturn().getResponse();
        assertThat(pdf.getContentType()).isEqualTo("application/pdf");

        mockMvc.perform(get("/api/v1/platform/gyms/{g}/branches/{b}/join-qr", gym.getId(), fx.gymB().branch1().branch().getId())
                .header("Authorization", admin)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/platform/gyms/{g}/branches/{b}/join-qr", gym.getId(), b1.getId())
                .header("Authorization", bearer(accessTokenFor(fx.gymA().owner())))).andExpect(status().isForbidden());
    }
}
