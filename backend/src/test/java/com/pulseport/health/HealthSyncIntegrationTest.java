package com.pulseport.health;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.platform.PlanFeature;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.12 health sync: device token, fill-only rules, idempotency, edit window, workouts, weight, feature and revocation. */
class HealthSyncIntegrationTest extends IntegrationTestSupport {

    @Autowired private DailyHealthLogRepository dailyRepository;
    @Autowired private WorkoutLogRepository workoutRepository;
    @Autowired private WeightLogRepository weightRepository;

    private TenantFixture fx;
    private User member;
    private String token;
    private LocalDate today;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.HEALTH_SYNC);
        member = fx.gymA().branch1().members().get(0);
        token = bearer(accessTokenFor(member));
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
        mockMvc.perform(put("/api/v1/me/settings").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"healthDataConsent\": true}")).andExpect(status().isOk());
    }

    private String enable() throws Exception {
        String body = mockMvc.perform(post("/api/v1/me/health-sync/device").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"deviceName\": \"Pixel 8\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status.enabled").value(true))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.token");
    }

    private ResultActions deviceSync(String deviceToken, String days) throws Exception {
        return mockMvc.perform(post("/api/v1/device/health-sync").header("X-Device-Token", deviceToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"source\": \"HEALTH_CONNECT\", \"days\": [%s]}".formatted(days)));
    }

    private String day(LocalDate date, String fields) {
        return "{\"date\": \"%s\"%s}".formatted(date, fields.isEmpty() ? "" : ", " + fields);
    }

    @Test
    @DisplayName("the phone fills steps, sleep, heart rate, calories, weight and workouts; a second send changes nothing")
    void fillsAndIsIdempotent() throws Exception {
        String device = enable();
        LocalDate yesterday = today.minusDays(1);
        String payload = day(yesterday, """
                "steps": 8421, "sleepStart": "%sT22:40:00+05:30", "sleepEnd": "%sT06:10:00+05:30", "restingHeartRate": 61,
                "activeCalories": 420, "weightKg": 72.36,
                "exercises": [{"id": "hc-run-1", "type": "RUNNING", "start": "%sT07:00:00+05:30", "end": "%sT07:31:00+05:30"},
                              {"id": "hc-x-2", "type": "FENCING", "start": "%sT18:00:00+05:30", "end": "%sT18:20:00+05:30"}]"""
                .formatted(yesterday.minusDays(1), yesterday, yesterday, yesterday, yesterday, yesterday))
                + ", " + day(today, "\"steps\": 1200");
        deviceSync(device, payload).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.daysApplied").value(2))
                .andExpect(jsonPath("$.data.stepsUpdated").value(2))
                .andExpect(jsonPath("$.data.sleepUpdated").value(1))
                .andExpect(jsonPath("$.data.weightsUpdated").value(1))
                .andExpect(jsonPath("$.data.workoutsAdded").value(2));

        DailyHealthLog log = dailyRepository.findByMemberIdAndLogDate(member.getId(), yesterday).orElseThrow();
        assertThat(log.getSteps()).isEqualTo(8421);
        assertThat(log.getSleepMinutes()).isEqualTo(450);
        assertThat(log.getStepsSource()).isEqualTo(LogSource.MOBILE_APP);
        assertThat(log.getTotalCaloriesBurned()).isGreaterThan(0);
        assertThat(weightRepository.findByMemberIdAndLogDate(member.getId(), yesterday).orElseThrow().getWeightKg())
                .isEqualByComparingTo(new BigDecimal("72.4"));
        assertThat(workoutRepository.findByMemberIdAndLogDateOrderByIdAsc(member.getId(), yesterday)).hasSize(2)
                .allMatch(w -> w.getSource() == LogSource.MOBILE_APP);

        deviceSync(device, payload).andExpect(jsonPath("$.data.stepsUpdated").value(0))
                .andExpect(jsonPath("$.data.sleepUpdated").value(0))
                .andExpect(jsonPath("$.data.weightsUpdated").value(0))
                .andExpect(jsonPath("$.data.workoutsAdded").value(0));
        assertThat(workoutRepository.findByMemberIdAndLogDateOrderByIdAsc(member.getId(), yesterday)).hasSize(2);

        mockMvc.perform(get("/api/v1/me/logs/daily").param("date", yesterday.toString()).header("Authorization", token))
                .andExpect(jsonPath("$.data.stepsFromPhone").value(true))
                .andExpect(jsonPath("$.data.restingHeartRate").value(61))
                .andExpect(jsonPath("$.data.activeCalories").value(420));
        mockMvc.perform(get("/api/v1/me/health-sync").header("Authorization", token))
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andExpect(jsonPath("$.data.deviceName").value("Pixel 8"))
                .andExpect(jsonPath("$.data.lastSyncAt", notNullValue()));
    }

    @Test
    @DisplayName("typed values win: the phone never overwrites them, and saving the phone's value unchanged keeps it from the phone")
    void typedValuesWin() throws Exception {
        String device = enable();
        mockMvc.perform(put("/api/v1/me/logs/daily/{date}", today).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"steps\": 5000, \"waterGlasses\": 6}")).andExpect(status().isOk());
        deviceSync(device, day(today, "\"steps\": 9000, \"sleepMinutes\": 400")).andExpect(jsonPath("$.data.stepsUpdated").value(0))
                .andExpect(jsonPath("$.data.sleepUpdated").value(1))
                // D74: the kept typed steps are reported, the filled sleep is not
                .andExpect(jsonPath("$.data.keptManual.length()").value(1))
                .andExpect(jsonPath("$.data.keptManual[0].date").value(today.toString()))
                .andExpect(jsonPath("$.data.keptManual[0].field").value("STEPS"));
        // The same value as typed is no conflict
        deviceSync(device, day(today, "\"steps\": 5000")).andExpect(jsonPath("$.data.keptManual").isEmpty());
        DailyHealthLog log = dailyRepository.findByMemberIdAndLogDate(member.getId(), today).orElseThrow();
        assertThat(log.getSteps()).isEqualTo(5000);
        assertThat(log.getWaterGlasses()).isEqualTo((short) 6);

        // The day form sends the phone's sleep back unchanged: it stays the phone's, so later syncs update it
        mockMvc.perform(put("/api/v1/me/logs/daily/{date}", today).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"steps\": 5000, \"sleepMinutes\": 400, \"waterGlasses\": 7}"))
                .andExpect(jsonPath("$.data.sleepFromPhone").value(true));
        deviceSync(device, day(today, "\"sleepMinutes\": 420")).andExpect(jsonPath("$.data.sleepUpdated").value(1));
        // A typed weight is kept
        mockMvc.perform(post("/api/v1/me/weights").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\": \"%s\", \"weightKg\": 70.0}".formatted(today))).andExpect(status().isOk());
        deviceSync(device, day(today, "\"weightKg\": 75")).andExpect(jsonPath("$.data.weightsUpdated").value(0))
                .andExpect(jsonPath("$.data.keptManual[0].field").value("WEIGHT"));
    }

    @Test
    @DisplayName("days outside the last 7 and in the future are skipped; sync off revokes the token; the session sync needs sync on")
    void windowRevocationAndFeature() throws Exception {
        String device = enable();
        deviceSync(device, day(today.minusDays(7), "\"steps\": 100") + ", " + day(today.plusDays(1), "\"steps\": 100") + ", "
                + day(today.minusDays(6), "\"steps\": 100"))
                .andExpect(jsonPath("$.data.daysApplied").value(1))
                .andExpect(jsonPath("$.data.daysSkipped").value(2));

        mockMvc.perform(post("/api/v1/me/health-sync").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"source\": \"HEALTH_CONNECT\", \"days\": [%s]}".formatted(day(today, "\"steps\": 300"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.stepsUpdated").value(1));

        // Turning sync on again replaces the old phone
        String second = enable();
        deviceSync(device, day(today, "\"steps\": 1")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/me/health-sync/device").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(false));
        deviceSync(second, day(today, "\"steps\": 1")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"));
        deviceSync("", day(today, "\"steps\": 1")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/me/health-sync").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"source\": \"HEALTH_CONNECT\", \"days\": [%s]}".formatted(day(today, "\"steps\": 300"))))
                .andExpect(status().isUnprocessableEntity());

        String third = enable();
        subscribeGym(fx.gymA().gym(), PlanFeature.CLASSES);
        deviceSync(third, day(today, "\"steps\": 1")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
        mockMvc.perform(get("/api/v1/me/health-sync").header("Authorization", token)).andExpect(jsonPath("$.data.available").value(false));
        mockMvc.perform(post("/api/v1/me/health-sync/device").header("Authorization", token)).andExpect(status().isForbidden());
    }
}
