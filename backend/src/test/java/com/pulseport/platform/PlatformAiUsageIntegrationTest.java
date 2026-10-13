package com.pulseport.platform;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * GET /platform/ai-usage (M6.1). The test database is shared, so usage is seeded on 2021 dates that no
 * other test uses and every assertion is limited to that range.
 */
class PlatformAiUsageIntegrationTest extends IntegrationTestSupport {

    private static final String URL = "/api/v1/platform/ai-usage";
    private static final LocalDate D1 = LocalDate.of(2021, 2, 1);

    @Autowired private JdbcTemplate jdbc;

    @Test
    @DisplayName("sums requests and tokens per day (zero days included) and per gym, most requests first, and filters by gym")
    void aggregatesPerDayAndGym() throws Exception {
        String admin = adminToken();
        Gym busy = createGym(GymStatus.ACTIVE);
        Gym quiet = createGym(GymStatus.GRACE);
        Branch busyBranch = createBranch(busy);
        Branch quietBranch = createBranch(quiet);
        User a = member(busy, busyBranch);
        User b = member(busy, busyBranch);
        User c = member(quiet, quietBranch);
        usage(busy, a, D1, 5, 500);
        usage(busy, b, D1, 2, 120);
        usage(busy, a, D1.plusDays(2), 1, 80);
        usage(quiet, c, D1.plusDays(2), 3, 300);
        usage(quiet, c, D1.plusDays(9), 4, 50);   // outside the range below

        String body = report(admin, "?from=" + D1 + "&to=" + D1.plusDays(3));

        assertThat((String) JsonPath.read(body, "$.data.from")).isEqualTo(D1.toString());
        assertThat((String) JsonPath.read(body, "$.data.to")).isEqualTo(D1.plusDays(3).toString());
        assertThat((Integer) JsonPath.read(body, "$.data.totals.requests")).isEqualTo(11);
        assertThat((Integer) JsonPath.read(body, "$.data.totals.tokens")).isEqualTo(1000);
        assertThat((Integer) JsonPath.read(body, "$.data.totals.members")).isEqualTo(3);
        assertThat((Integer) JsonPath.read(body, "$.data.totals.gyms")).isEqualTo(2);
        assertThat((List<String>) JsonPath.read(body, "$.data.days[*].date"))
                .containsExactly("2021-02-01", "2021-02-02", "2021-02-03", "2021-02-04");
        assertThat((List<Integer>) JsonPath.read(body, "$.data.days[*].requests")).containsExactly(7, 0, 4, 0);
        assertThat((List<Integer>) JsonPath.read(body, "$.data.days[*].tokens")).containsExactly(620, 0, 380, 0);

        assertThat((List<Integer>) JsonPath.read(body, "$.data.gyms[*].gymId")).containsExactly(busy.getId().intValue(), quiet.getId().intValue());
        assertThat((Integer) JsonPath.read(body, "$.data.gyms[0].requests")).isEqualTo(8);
        assertThat((Integer) JsonPath.read(body, "$.data.gyms[0].tokens")).isEqualTo(700);
        assertThat((Integer) JsonPath.read(body, "$.data.gyms[0].members")).isEqualTo(2);
        assertThat((String) JsonPath.read(body, "$.data.gyms[0].lastUsedOn")).isEqualTo("2021-02-03");
        assertThat((String) JsonPath.read(body, "$.data.gyms[0].name")).isEqualTo(busy.getName());
        assertThat((String) JsonPath.read(body, "$.data.gyms[1].status")).isEqualTo("GRACE");
        assertThat((Integer) JsonPath.read(body, "$.data.globalDailyCap")).isPositive();

        String one = report(admin, "?from=" + D1 + "&to=" + D1.plusDays(3) + "&gymId=" + quiet.getId());
        assertThat((Integer) JsonPath.read(one, "$.data.gymId")).isEqualTo(quiet.getId().intValue());
        assertThat((Integer) JsonPath.read(one, "$.data.totals.requests")).isEqualTo(3);
        assertThat((Integer) JsonPath.read(one, "$.data.totals.gyms")).isEqualTo(1);
        assertThat((List<Integer>) JsonPath.read(one, "$.data.days[*].requests")).containsExactly(0, 0, 3, 0);
        assertThat((List<Integer>) JsonPath.read(one, "$.data.gyms[*].gymId")).containsExactly(quiet.getId().intValue());
    }

    @Test
    @DisplayName("defaults to the last 30 days ending today in India time")
    void defaultRange() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        String body = report(adminToken(), "");
        assertThat((String) JsonPath.read(body, "$.data.to")).isEqualTo(today.toString());
        assertThat((String) JsonPath.read(body, "$.data.from")).isEqualTo(today.minusDays(29).toString());
        assertThat((List<?>) JsonPath.read(body, "$.data.days")).hasSize(30);
        assertThat((Object) JsonPath.read(body, "$.data.gymId")).isNull();
    }

    @Test
    @DisplayName("an end before the start or a range over 92 days is VALIDATION_ERROR on to; an unknown gym is 404")
    void validation() throws Exception {
        String admin = adminToken();
        mockMvc.perform(get(URL + "?from=2021-02-10&to=2021-02-01").header("Authorization", admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("to"));
        mockMvc.perform(get(URL + "?from=2021-01-01&to=2021-04-02").header("Authorization", admin))   // 92 days
                .andExpect(status().isOk());
        mockMvc.perform(get(URL + "?from=2021-01-01&to=2021-04-03").header("Authorization", admin))   // 93 days
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("to"));
        mockMvc.perform(get(URL + "?gymId=999999999").header("Authorization", admin))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("only the Platform Admin can read it: owner, branch admin and member get 403, no token 401")
    void roles() throws Exception {
        Gym gym = createGym(GymStatus.ACTIVE);
        Branch branch = createBranch(gym);
        for (User user : List.of(createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null),
                createUser(Role.BRANCH_ADMIN, gym.getId(), branch.getId(), "ACTIVE", null), member(gym, branch))) {
            mockMvc.perform(get(URL).header("Authorization", bearer(accessTokenFor(user)))).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    private String adminToken() throws Exception {
        return bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
    }

    private User member(Gym gym, Branch branch) {
        return createUser(Role.MEMBER, gym.getId(), branch.getId(), "ACTIVE", null);
    }

    private void usage(Gym gym, User member, LocalDate day, int requests, int tokens) {
        jdbc.update("INSERT INTO ai_usage_daily (gym_id, member_id, usage_date, request_count, tokens_used) VALUES (?, ?, ?, ?, ?)",
                gym.getId(), member.getId(), day, requests, tokens);
    }

    private String report(String token, String query) throws Exception {
        return mockMvc.perform(get(URL + query).header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
}
