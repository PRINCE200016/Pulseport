package com.pulseport.attendance;

import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.platform.PlanFeature;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Round 1 #2 (D69): punch-in only near the branch when its geofence is on; the location is never kept. */
@ExtendWith(OutputCaptureExtension.class)
class PunchGeofenceIntegrationTest extends IntegrationTestSupport {

    // Branch at 18.520430, 73.856743; 0.001 degrees of latitude is about 111 m
    private static final String NEAR = "{\"latitude\": 18.521234, \"longitude\": 73.856743, \"accuracyM\": 20}";
    private static final String FAR = "{\"latitude\": 18.537777, \"longitude\": 73.856743, \"accuracyM\": 15}";

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private AttendanceRepository attendanceRepository;

    private TenantFixture fx;
    private Branch branch;
    private String owner;
    private User member;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.SELF_CHECK_IN);
        branch = fx.gymA().branch1().branch();
        branch.setAttendanceEnabled(true);
        branch = branchRepository.save(branch);
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        member = fx.gymA().branch1().members().get(0);
        LocalDate today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
        MembershipPlan plan = planRepository.save(MembershipPlan.builder().gymId(member.getGymId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Plan")).durationDays(30).price(BigDecimal.TEN).build());
        membershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(today.minusDays(5)).endDate(today.plusDays(25))
                .status(MembershipStatus.ACTIVE).build());
    }

    private ResultActions location(String body) throws Exception {
        return mockMvc.perform(put("/api/v1/owner/branches/{id}/location", branch.getId()).header("Authorization", owner)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions punchIn(String body) throws Exception {
        var request = post("/api/v1/me/attendance/punch-in").header("Authorization", bearer(accessTokenFor(member)))
                .contentType(MediaType.APPLICATION_JSON);
        return mockMvc.perform(body == null ? request : request.content(body));
    }

    private ResultActions current() throws Exception {
        return mockMvc.perform(get("/api/v1/me/attendance/current").header("Authorization", bearer(accessTokenFor(member))));
    }

    @Test
    @DisplayName("the owner turns the geofence on only with a location; clearing the location turns it off")
    void ownerSettings() throws Exception {
        location("{\"geofenceEnabled\": true}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("BRANCH_LOCATION_MISSING"));
        location("{\"latitude\": 18.52043, \"longitude\": 73.856743, \"geofenceEnabled\": true, \"geofenceRadiusM\": 20}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("geofenceRadiusM"));
        location("{\"latitude\": 18.52043, \"longitude\": 73.856743, \"geofenceEnabled\": true, \"geofenceRadiusM\": 300}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.geofenceEnabled").value(true))
                .andExpect(jsonPath("$.data.geofenceRadiusM").value(300));
        // Settings omitted: kept
        location("{\"latitude\": 18.52043, \"longitude\": 73.856743}")
                .andExpect(jsonPath("$.data.geofenceEnabled").value(true))
                .andExpect(jsonPath("$.data.geofenceRadiusM").value(300));
        location("{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latitude").doesNotExist())
                .andExpect(jsonPath("$.data.geofenceEnabled").value(false));
    }

    @Test
    @DisplayName("without a geofence punch-in needs no location, as before")
    void noGeofence() throws Exception {
        current().andExpect(jsonPath("$.data.geofenceRequired").value(false));
        punchIn(null).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("with a geofence: no location or a poor fix is LOCATION_REQUIRED, outside is LOCATION_TOO_FAR, inside punches in")
    void geofence(CapturedOutput output) throws Exception {
        location("{\"latitude\": 18.52043, \"longitude\": 73.856743, \"geofenceEnabled\": true}").andExpect(status().isOk());
        current().andExpect(jsonPath("$.data.geofenceRequired").value(true));

        punchIn(null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("LOCATION_REQUIRED"));
        punchIn("{\"latitude\": 18.52043, \"longitude\": 73.856743}")
                .andExpect(jsonPath("$.errorCode").value("LOCATION_REQUIRED"));
        punchIn("{\"latitude\": 18.52043, \"longitude\": 73.856743, \"accuracyM\": 450}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("LOCATION_REQUIRED"))
                .andExpect(jsonPath("$.message").value("Your location is not precise enough. Try again in the open, or scan the QR code at the gym"));
        punchIn(FAR)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("LOCATION_TOO_FAR"));
        punchIn("{\"latitude\": 95, \"longitude\": 73.856743, \"accuracyM\": 10}").andExpect(status().isBadRequest());
        assertThat(attendanceRepository.findAll()).noneMatch(a -> a.getMemberId().equals(member.getId()));

        punchIn(NEAR).andExpect(status().isCreated()).andExpect(jsonPath("$.data.method").value("APP"));
        // Never in a log line
        assertThat(output.getAll()).doesNotContain("18.537777").doesNotContain("18.521234");
    }
}
