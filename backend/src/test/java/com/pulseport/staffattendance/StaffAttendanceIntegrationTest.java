package com.pulseport.staffattendance;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.platform.PlanFeature;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.9 staff attendance: staff records, check-in/out, days, payroll and export, scope and feature. */
class StaffAttendanceIntegrationTest extends IntegrationTestSupport {

    private TenantFixture fx;
    private String owner;
    private String admin1;
    private long branch1;
    private LocalDate today;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.STAFF_ATTENDANCE);
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        admin1 = bearer(accessTokenFor(fx.gymA().branch1().admin()));
        branch1 = fx.gymA().branch1().branch().getId();
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
    }

    private long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    private ResultActions json(MockHttpServletRequestBuilder req, String token, String body) throws Exception {
        return mockMvc.perform(req.header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private long addStaff(String name, long branchId, int salary) throws Exception {
        return id(json(post("/api/v1/owner/staff-members"), owner,
                "{\"branchId\": %d, \"staffType\": \"RECEPTION\", \"name\": \"%s\", \"monthlySalary\": %d}".formatted(branchId, name, salary))
                .andExpect(status().isCreated()));
    }

    @Test
    @DisplayName("owner adds staff; branch admin checks in and out, marks leave; payroll and export reflect the days")
    void recordAndPay() throws Exception {
        long staff = addStaff("Sunita Devi", branch1, 15000);
        // Branch admins record days but cannot add staff or see salaries
        json(post("/api/v1/owner/staff-members"), admin1,
                "{\"branchId\": %d, \"staffType\": \"OTHER\", \"name\": \"x\", \"monthlySalary\": 1}".formatted(branch1))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/manage/staff-members").header("Authorization", admin1))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].monthlySalary").value(nullValue()));

        mockMvc.perform(post("/api/v1/manage/staff-members/{id}/check-in", staff).header("Authorization", admin1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("PRESENT"));
        mockMvc.perform(post("/api/v1/manage/staff-members/{id}/check-in", staff).header("Authorization", admin1))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(post("/api/v1/manage/staff-members/{id}/check-out", staff).header("Authorization", admin1))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/manage/staff-members/{id}/check-out", staff).header("Authorization", admin1))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(get("/api/v1/manage/staff-members").header("Authorization", owner))
                .andExpect(jsonPath("$.data[0].todayStatus").value("PRESENT"))
                .andExpect(jsonPath("$.data[0].monthlySalary").value(15000.0));

        // A day earlier this month (or last month on the 1st): paid leave
        LocalDate earlier = today.minusDays(1);
        json(put("/api/v1/manage/staff-members/{id}/days/{date}", staff, earlier), admin1, "{\"status\": \"PAID_LEAVE\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.checkIn").value(nullValue()));

        YearMonth month = YearMonth.from(today);
        int expectedPayable = earlier.getMonthValue() == today.getMonthValue() ? 2 : 1;
        mockMvc.perform(get("/api/v1/owner/staff-payroll").param("month", month.toString()).header("Authorization", owner))
                .andExpect(jsonPath("$.data.staff", hasSize(1)))
                .andExpect(jsonPath("$.data.staff[0].present").value(1))
                .andExpect(jsonPath("$.data.staff[0].payableDays").value((double) expectedPayable))
                .andExpect(jsonPath("$.data.staff[0].countedDays").value(today.getDayOfMonth()))
                .andExpect(jsonPath("$.data.totalSalary").value(15000.0));
        mockMvc.perform(get("/api/v1/owner/staff-payroll").header("Authorization", admin1)).andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/manage/staff-members/{id}/days", staff).header("Authorization", admin1))
                .andExpect(jsonPath("$.data.summary.present").value(1))
                .andExpect(jsonPath("$.data.summary.salaryDue").value(nullValue()));

        mockMvc.perform(get("/api/v1/owner/staff-payroll/export").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", startsWith("attachment; filename=\"pulseport-")));

        mockMvc.perform(delete("/api/v1/manage/staff-members/{id}/days/{date}", staff, earlier).header("Authorization", admin1))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("rules: future day, too old, times order, inactive staff, links to admins and trainers of the branch only")
    void rules() throws Exception {
        long staff = addStaff("Ramesh", branch1, 12000);
        json(put("/api/v1/manage/staff-members/{id}/days/{date}", staff, today.plusDays(1)), owner, "{\"status\": \"PRESENT\"}")
                .andExpect(status().isBadRequest());
        json(put("/api/v1/manage/staff-members/{id}/days/{date}", staff, today.minusMonths(2).withDayOfMonth(1)), owner,
                "{\"status\": \"PRESENT\"}").andExpect(status().isBadRequest());
        json(put("/api/v1/manage/staff-members/{id}/days/{date}", staff, today), owner,
                "{\"status\": \"PRESENT\", \"checkIn\": \"18:00\", \"checkOut\": \"09:00\"}").andExpect(status().isBadRequest());
        json(put("/api/v1/manage/staff-members/{id}/days/{date}", staff, today), owner,
                "{\"status\": \"PRESENT\", \"checkIn\": \"09:00\", \"checkOut\": \"17:30\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.hours").value(8.5));

        long admin2Id = fx.gymA().branch2().admin().getId();
        json(post("/api/v1/owner/staff-members"), owner,
                "{\"branchId\": %d, \"staffType\": \"BRANCH_ADMIN\", \"userId\": %d, \"name\": \"Wrong branch\", \"monthlySalary\": 1}"
                        .formatted(branch1, admin2Id)).andExpect(status().isBadRequest());
        long admin1Id = fx.gymA().branch1().admin().getId();
        long adminStaff = id(json(post("/api/v1/owner/staff-members"), owner,
                "{\"branchId\": %d, \"staffType\": \"BRANCH_ADMIN\", \"userId\": %d, \"name\": \"Admin one\", \"monthlySalary\": 20000}"
                        .formatted(branch1, admin1Id)).andExpect(status().isCreated()));
        json(post("/api/v1/owner/staff-members"), owner,
                "{\"branchId\": %d, \"staffType\": \"BRANCH_ADMIN\", \"userId\": %d, \"name\": \"Again\", \"monthlySalary\": 1}"
                        .formatted(branch1, admin1Id)).andExpect(status().isConflict());
        // A Branch Admin never records their own attendance
        mockMvc.perform(post("/api/v1/manage/staff-members/{id}/check-in", adminStaff).header("Authorization", admin1))
                .andExpect(status().isForbidden());

        json(put("/api/v1/owner/staff-members/{id}", staff), owner,
                "{\"staffType\": \"RECEPTION\", \"name\": \"Ramesh\", \"monthlySalary\": 12000, \"weeklyOff\": 1, \"active\": false}")
                .andExpect(jsonPath("$.data.active").value(false)).andExpect(jsonPath("$.data.weeklyOff").value(1));
        mockMvc.perform(post("/api/v1/manage/staff-members/{id}/check-in", staff).header("Authorization", owner))
                .andExpect(status().isUnprocessableEntity());
        json(post("/api/v1/owner/staff-members"), owner, "{\"staffType\": \"OTHER\", \"name\": \"No branch\", \"monthlySalary\": 1}")
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("scope: a Branch Admin sees own-branch staff only; other gyms are 404; feature off is 403")
    void scopeAndFeature() throws Exception {
        long other = addStaff("Branch two", fx.gymA().branch2().branch().getId(), 10000);
        mockMvc.perform(get("/api/v1/manage/staff-members").header("Authorization", admin1)).andExpect(jsonPath("$.data", hasSize(0)));
        mockMvc.perform(post("/api/v1/manage/staff-members/{id}/check-in", other).header("Authorization", admin1))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/manage/staff-members/{id}/days", other).header("Authorization", admin1))
                .andExpect(status().isNotFound());
        String ownerB = bearer(accessTokenFor(fx.gymB().owner()));
        subscribeGym(fx.gymB().gym(), PlanFeature.STAFF_ATTENDANCE);
        json(put("/api/v1/owner/staff-members/{id}", other), ownerB, "{\"staffType\": \"OTHER\", \"name\": \"x\", \"monthlySalary\": 1}")
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/owner/staff-payroll").header("Authorization", ownerB)).andExpect(jsonPath("$.data.staff", hasSize(0)));

        subscribeGym(fx.gymA().gym(), PlanFeature.FREEZE);
        mockMvc.perform(get("/api/v1/manage/staff-members").header("Authorization", owner))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
    }
}
