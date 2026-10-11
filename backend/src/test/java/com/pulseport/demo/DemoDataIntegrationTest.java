package com.pulseport.demo;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M4.4: the demo data loads once, is usable through the API, and is refused in production. */
class DemoDataIntegrationTest extends IntegrationTestSupport {

    @Autowired private DemoData demoData;
    @Autowired private DailyHealthLogRepository dailyHealthLogRepository;

    @Test
    @DisplayName("seeds once; the demo owner sees a populated dashboard")
    void seedsOnce() throws Exception {
        boolean created = demoData.seed();
        assertThat(demoData.seed()).isFalse();
        if (!created) {
            return; // another test already seeded this shared database
        }
        User owner = userRepository.findByEmailIgnoreCase(DemoData.MARKER_EMAIL).orElseThrow();
        assertThat(owner.getRole()).isEqualTo(Role.GYM_OWNER);
        assertThat(userRepository.countByGymIdAndRoleAndStatus(owner.getGymId(), Role.MEMBER, "ACTIVE")).isPositive();
        assertThat(dailyHealthLogRepository.count()).isPositive();

        String token = JsonPath.read(login(DemoData.MARKER_EMAIL, DemoData.PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.data.accessToken");
        String body = mockMvc.perform(get("/api/v1/manage/dashboard").header("Authorization", bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(((Number) JsonPath.read(body, "$.data.activeMembers")).intValue()).isGreaterThan(10);
        assertThat(((Number) JsonPath.read(body, "$.data.pendingApprovals")).intValue()).isEqualTo(1);
        assertThat((java.util.List<?>) JsonPath.read(body, "$.data.branches")).hasSize(2);
    }

    @Test
    @DisplayName("refuses to run when the prod profile is active")
    void refusesInProduction() {
        Environment prod = mock(Environment.class);
        when(prod.matchesProfiles("prod")).thenReturn(true);
        DemoData guarded = new DemoData(prod, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        assertThatThrownBy(guarded::seed).isInstanceOf(IllegalStateException.class).hasMessageContaining("production");
    }
}
