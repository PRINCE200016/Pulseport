package com.pulseport.attendance;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M5.4: optional attendance, only for branches with the flag on; scopes and tenant isolation. */
class AttendanceIntegrationTest extends IntegrationTestSupport {

    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private User member1;   // gym A, branch 1 (attendance on)
    private User member2;   // gym A, branch 2 (attendance off)
    private User memberB;   // gym B, branch 1 (attendance on)

    @BeforeEach
    void setUp() {
        fx = createTenantFixture();
        enable(fx.gymA().branch1().branch());
        enable(fx.gymB().branch1().branch());
        member1 = withCode(fx.gymA().branch1().members().get(0));
        member2 = withCode(fx.gymA().branch2().members().get(0));
        memberB = withCode(fx.gymB().branch1().members().get(0));
    }

    private void enable(Branch branch) {
        branch.setAttendanceEnabled(true);
        branchRepository.save(branch);
    }

    private User withCode(User member) {
        member.setUserCode(unique("M").toUpperCase());
        return userRepository.save(member);
    }

    private ResultActions checkIn(User staff, String code, Long branchId) throws Exception {
        String body = branchId == null ? "{\"memberCode\":\"%s\"}".formatted(code)
                : "{\"memberCode\":\"%s\",\"branchId\":%d}".formatted(code, branchId);
        return mockMvc.perform(post("/api/v1/manage/attendance/check-in").header("Authorization", bearer(accessTokenFor(staff)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions checkOut(User staff, long id) throws Exception {
        return mockMvc.perform(patch("/api/v1/manage/attendance/{id}/check-out", id).header("Authorization", bearer(accessTokenFor(staff))));
    }

    private ResultActions list(User user, String query) throws Exception {
        return mockMvc.perform(get("/api/v1/manage/attendance" + query).header("Authorization", bearer(accessTokenFor(user))));
    }

    private static long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    @Test
    @DisplayName("branch admin checks a member in (lower-case code works), once at a time, then out; all audited")
    void checkInAndOut() throws Exception {
        User admin = fx.gymA().branch1().admin();
        ResultActions in = checkIn(admin, member1.getUserCode().toLowerCase(), null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.memberId").value(member1.getId()))
                .andExpect(jsonPath("$.data.memberCode").value(member1.getUserCode()))
                .andExpect(jsonPath("$.data.branchId").value(fx.gymA().branch1().branch().getId()))
                .andExpect(jsonPath("$.data.checkInAt", notNullValue()))
                .andExpect(jsonPath("$.data.checkOutAt", nullValue()));
        long visit = id(in);
        checkIn(admin, member1.getUserCode(), null).andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("DUPLICATE"));

        list(admin, "").andExpect(status().isOk()).andExpect(jsonPath("$.data.items[*].id", contains((int) visit)));

        checkOut(admin, visit).andExpect(status().isOk()).andExpect(jsonPath("$.data.checkOutAt", notNullValue()));
        checkOut(admin, visit).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));
        checkIn(admin, member1.getUserCode(), null).andExpect(status().isCreated());   // a second visit the same day

        assertThat(auditLogRepository.findAll().stream().filter(a -> a.getActorUserId() != null
                        && a.getActorUserId().equals(admin.getId())).map(a -> a.getAction()).toList())
                .contains("ATTENDANCE_CHECK_IN", "ATTENDANCE_CHECK_OUT");
    }

    @Test
    @DisplayName("attendance switched off: check-in, check-out and the list are FORBIDDEN")
    void flagOff() throws Exception {
        long visit = id(checkIn(fx.gymA().owner(), member2.getUserCode(), fx.gymA().branch1().branch().getId())
                .andExpect(status().isCreated()));
        checkIn(fx.gymA().branch2().admin(), member2.getUserCode(), null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
        checkIn(fx.gymA().owner(), member2.getUserCode(), fx.gymA().branch2().branch().getId()).andExpect(status().isForbidden());
        list(fx.gymA().branch2().admin(), "").andExpect(status().isForbidden());
        list(fx.gymA().owner(), "?branchId=" + fx.gymA().branch2().branch().getId()).andExpect(status().isForbidden());

        Branch branch1 = fx.gymA().branch1().branch();
        branch1.setAttendanceEnabled(false);
        branchRepository.save(branch1);
        checkOut(fx.gymA().branch1().admin(), visit).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("owner checks in any gym member at a chosen branch; branchId is required for the owner")
    void ownerCheckIn() throws Exception {
        checkIn(fx.gymA().owner(), member2.getUserCode(), null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        long visit = id(checkIn(fx.gymA().owner(), member2.getUserCode(), fx.gymA().branch1().branch().getId())
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.branchId").value(fx.gymA().branch1().branch().getId())));
        list(fx.gymA().owner(), "").andExpect(status().isOk()).andExpect(jsonPath("$.data.items[*].id", hasItem((int) visit)));
        list(fx.gymA().branch1().admin(), "").andExpect(jsonPath("$.data.items[*].id", hasItem((int) visit)));
    }

    @Test
    @DisplayName("scope: other branches and other gyms are 404; inactive members cannot check in; members are forbidden")
    void scopeAndIsolation() throws Exception {
        User admin1 = fx.gymA().branch1().admin();
        checkIn(admin1, member2.getUserCode(), null).andExpect(status().isNotFound());            // member of another branch
        checkIn(admin1, memberB.getUserCode(), null).andExpect(status().isNotFound());            // member of another gym
        checkIn(fx.gymB().owner(), member1.getUserCode(), fx.gymB().branch1().branch().getId()).andExpect(status().isNotFound());
        checkIn(fx.gymB().owner(), memberB.getUserCode(), fx.gymA().branch1().branch().getId()).andExpect(status().isNotFound());
        checkIn(admin1, member1.getUserCode(), fx.gymA().branch2().branch().getId()).andExpect(status().isNotFound()); // not own branch

        long visit = id(checkIn(fx.gymB().branch1().admin(), memberB.getUserCode(), null).andExpect(status().isCreated()));
        checkOut(admin1, visit).andExpect(status().isNotFound());
        checkOut(fx.gymA().owner(), visit).andExpect(status().isNotFound());
        list(fx.gymA().owner(), "").andExpect(jsonPath("$.data.items[*].id", not(hasItem((int) visit))));
        list(fx.gymA().owner(), "?branchId=" + fx.gymB().branch1().branch().getId()).andExpect(status().isNotFound());

        User inactive = fx.gymA().branch1().members().get(1);
        inactive.setUserCode(unique("M").toUpperCase());
        inactive.setStatus("INACTIVE");
        userRepository.save(inactive);
        checkIn(admin1, inactive.getUserCode(), null).andExpect(status().isUnprocessableEntity());

        list(member1, "").andExpect(status().isForbidden());
        checkIn(member1, member1.getUserCode(), null).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("members see their own visits and whether attendance is on")
    void myAttendance() throws Exception {
        long visit = id(checkIn(fx.gymA().branch1().admin(), member1.getUserCode(), null));
        id(checkIn(fx.gymB().branch1().admin(), memberB.getUserCode(), null));

        mockMvc.perform(get("/api/v1/me/attendance").header("Authorization", bearer(accessTokenFor(member1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attendanceEnabled").value(true))
                .andExpect(jsonPath("$.data.visits.items[*].id", contains((int) visit)));
        mockMvc.perform(get("/api/v1/me/attendance").header("Authorization", bearer(accessTokenFor(member2))))
                .andExpect(jsonPath("$.data.attendanceEnabled").value(false))
                .andExpect(jsonPath("$.data.visits.totalItems").value(0));
        mockMvc.perform(get("/api/v1/me/attendance").header("Authorization", bearer(accessTokenFor(fx.gymA().owner()))))
                .andExpect(status().isForbidden());
    }
}
