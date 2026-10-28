package com.pulseport.money;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.platform.PlanFeature;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** D83: owner expenses (CRUD, scope, validation, feature) and the profit view of the money dashboard. */
class ExpenseIntegrationTest extends IntegrationTestSupport {

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private ExpenseRepository expenseRepository;

    private TenantFixture fx;
    private String owner;
    private LocalDate today;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.MONEY_DASHBOARD);
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
    }

    private long create(Long branchId, String category, String amount, LocalDate date) throws Exception {
        String body = mockMvc.perform(post("/api/v1/owner/expenses").header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content(json(branchId, category, amount, date, " note ")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    private static String json(Long branchId, String category, String amount, LocalDate date, String note) {
        return "{\"date\": \"%s\", \"branchId\": %s, \"category\": \"%s\", \"amount\": %s, \"note\": \"%s\"}"
                .formatted(date, branchId, category, amount, note);
    }

    @Test
    @DisplayName("record, list, edit and delete expenses; dashboard expenses, profit, gym-wide and salary; Expenses sheet")
    void expensesAndProfit() throws Exception {
        Long b1 = fx.gymA().branch1().branch().getId();
        Long b2 = fx.gymA().branch2().branch().getId();
        long rent = create(null, "RENT", "300", today);
        create(b1, "ELECTRICITY", "200", today);
        long salary = create(b2, "SALARY", "150", today);
        create(b1, "OTHER", "999", today.minusMonths(1).withDayOfMonth(1));

        User m1 = fx.gymA().branch1().members().get(0);
        MembershipPlan plan = planRepository.save(MembershipPlan.builder().gymId(m1.getGymId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(new BigDecimal("1000.00")).build());
        membershipRepository.save(MemberMembership.builder().gymId(m1.getGymId()).branchId(b1).memberId(m1.getId()).planId(plan.getId())
                .startDate(today).endDate(today.plusDays(29)).status(MembershipStatus.ACTIVE).amount(new BigDecimal("1000"))
                .createdAt(Instant.now()).build());

        mockMvc.perform(get("/api/v1/owner/expenses").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items", hasSize(3))).andExpect(jsonPath("$.data.totalItems").value(3));
        mockMvc.perform(get("/api/v1/owner/expenses").param("gymWide", "true").header("Authorization", owner))
                .andExpect(jsonPath("$.data.items", hasSize(1))).andExpect(jsonPath("$.data.items[0].branchName").value(nullValue()))
                .andExpect(jsonPath("$.data.items[0].note").value("note"));
        mockMvc.perform(get("/api/v1/owner/expenses").param("branchId", String.valueOf(b1))
                        .param("from", today.minusMonths(1).withDayOfMonth(1).toString()).param("to", today.toString())
                        .header("Authorization", owner))
                .andExpect(jsonPath("$.data.items", hasSize(2)));

        mockMvc.perform(put("/api/v1/owner/expenses/{id}", salary).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content(json(b2, "SALARY", "100", today, "")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.amount").value(100.0))
                .andExpect(jsonPath("$.data.note").value(nullValue()));

        mockMvc.perform(get("/api/v1/owner/money").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1000.0))
                .andExpect(jsonPath("$.data.expenses").value(600.0))
                .andExpect(jsonPath("$.data.profit").value(400.0))
                .andExpect(jsonPath("$.data.gymWideExpenses").value(300.0))
                .andExpect(jsonPath("$.data.salaryExpenses").value(100.0))
                .andExpect(jsonPath("$.data.payrollSalaryDue").value(nullValue()))
                .andExpect(jsonPath("$.data.expenseCategories[0].category").value("RENT"))
                .andExpect(jsonPath("$.data.trend[5].expenses").value(600.0))
                .andExpect(jsonPath("$.data.trend[4].expenses").value(999.0))
                .andExpect(jsonPath("$.data.trend[4].profit").value(-999.0))
                .andExpect(jsonPath("$.data.branches[?(@.branchId == " + b1 + ")].expenses", contains(200.0)))
                .andExpect(jsonPath("$.data.branches[?(@.branchId == " + b1 + ")].profit", contains(800.0)));
        mockMvc.perform(get("/api/v1/owner/money").param("branchId", String.valueOf(b2)).header("Authorization", owner))
                .andExpect(jsonPath("$.data.expenses").value(100.0)).andExpect(jsonPath("$.data.gymWideExpenses").value(nullValue()));

        byte[] xlsx = mockMvc.perform(get("/api/v1/owner/money/export").header("Authorization", owner))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet sheet = wb.findSheet("Expenses").orElseThrow();
            assertThat(sheet.read()).hasSize(4);
        }

        mockMvc.perform(delete("/api/v1/owner/expenses/{id}", rent).header("Authorization", owner)).andExpect(status().isOk());
        assertThat(expenseRepository.findById(rent)).isEmpty();
    }

    @Test
    @DisplayName("future date and zero amount are 400; another gym's branch and expense are 404; no feature is 403; staff are 403")
    void rules() throws Exception {
        Long b1 = fx.gymA().branch1().branch().getId();
        mockMvc.perform(post("/api/v1/owner/expenses").header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                .content(json(b1, "RENT", "10", today.plusDays(1), "x"))).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/owner/expenses").header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                .content(json(b1, "RENT", "0", today, "x"))).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/owner/expenses").header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                .content(json(fx.gymB().branch1().branch().getId(), "RENT", "10", today, "x"))).andExpect(status().isNotFound());

        Expense other = expenseRepository.save(Expense.builder().gymId(fx.gymB().gym().getId()).expenseDate(today)
                .category(ExpenseCategory.RENT).amount(BigDecimal.TEN).build());
        mockMvc.perform(put("/api/v1/owner/expenses/{id}", other.getId()).header("Authorization", owner)
                .contentType(MediaType.APPLICATION_JSON).content(json(null, "RENT", "10", today, "x"))).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/owner/expenses/{id}", other.getId()).header("Authorization", owner)).andExpect(status().isNotFound());

        String ownerB = bearer(accessTokenFor(fx.gymB().owner()));
        mockMvc.perform(get("/api/v1/owner/expenses").header("Authorization", ownerB))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
        String admin = bearer(accessTokenFor(fx.gymA().branch1().admin()));
        mockMvc.perform(get("/api/v1/owner/expenses").header("Authorization", admin)).andExpect(status().isForbidden());
    }
}
