package com.pulseport.membership;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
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
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Round 1 #4 (D70): payment mode, per-gym receipt numbers, the receipt PDF and its signed link. */
@ExtendWith(OutputCaptureExtension.class)
class ReceiptIntegrationTest extends IntegrationTestSupport {

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private ReceiptNumbers receiptNumbers;
    @Autowired private TransactionTemplate transactionTemplate;

    private TenantFixture fx;
    private MembershipPlan plan;
    private String owner;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym());
        plan = planRepository.save(MembershipPlan.builder().gymId(fx.gymA().gym().getId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(new BigDecimal("1500")).build());
        owner = bearer(accessTokenFor(fx.gymA().owner()));
    }

    private String assign(User member, String extra) throws Exception {
        return mockMvc.perform(post("/api/v1/manage/members/{id}/memberships", member.getId()).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"planId\": %d%s}".formatted(plan.getId(), extra)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private static long id(String body) {
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    private static int number(String receiptNo) {
        return Integer.parseInt(receiptNo.substring(1));
    }

    @Test
    @DisplayName("an amount is a payment: CASH by default, the next receipt number of the gym; no amount, no receipt")
    void modesAndNumbers() throws Exception {
        List<User> members = new ArrayList<>(fx.gymA().branch1().members());
        members.addAll(fx.gymA().branch2().members());
        String cash = assign(members.get(0), ", \"amount\": 1500");
        String upi = assign(members.get(1), ", \"amount\": 1500, \"paymentMode\": \"UPI\"");
        String free = assign(members.get(2), ", \"amount\": 0, \"paymentMode\": \"CARD\"");
        String none = assign(members.get(3), "");

        assertThat((String) JsonPath.read(cash, "$.data.paymentMode")).isEqualTo("CASH");
        assertThat((String) JsonPath.read(upi, "$.data.paymentMode")).isEqualTo("UPI");
        String first = JsonPath.read(cash, "$.data.receiptNo");
        String second = JsonPath.read(upi, "$.data.receiptNo");
        assertThat(first).matches("R\\d{5}");
        assertThat(number(second)).isEqualTo(number(first) + 1);
        for (String body : List.of(free, none)) {
            assertThat((Object) JsonPath.read(body, "$.data.paymentMode")).isNull();
            assertThat((Object) JsonPath.read(body, "$.data.receiptNo")).isNull();
        }
        mockMvc.perform(get("/api/v1/manage/memberships/{id}/receipt", id(none)).header("Authorization", owner))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/manage/members/{id}/memberships", members.get(4).getId()).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"planId\": %d, \"paymentMode\": \"CHEQUE\"}".formatted(plan.getId())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("concurrent payments of one gym never share a receipt number")
    void concurrentNumbers() throws Exception {
        Long gymId = fx.gymA().gym().getId();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<String>> tasks = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                tasks.add(() -> transactionTemplate.execute(s -> receiptNumbers.next(gymId)));
            }
            Set<String> numbers = new HashSet<>();
            for (Future<String> f : pool.invokeAll(tasks)) {
                numbers.add(f.get());
            }
            assertThat(numbers).hasSize(40);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("receipt PDF for staff in scope and for the member; the signed link opens it without a token, once valid")
    void pdfAndLink(CapturedOutput output) throws Exception {
        User member = fx.gymA().branch1().members().get(0);
        long membershipId = id(assign(member, ", \"amount\": 2000, \"paymentMode\": \"CARD\""));

        mockMvc.perform(get("/api/v1/manage/memberships/{id}/receipt", membershipId).param("lang", "hi").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Cache-Control", "no-store"));
        mockMvc.perform(get("/api/v1/manage/memberships/{id}/receipt", membershipId).param("lang", "fr").header("Authorization", owner))
                .andExpect(status().isBadRequest());
        // Branch 2's admin and gym B are out of scope
        mockMvc.perform(get("/api/v1/manage/memberships/{id}/receipt", membershipId)
                .header("Authorization", bearer(accessTokenFor(fx.gymA().branch2().admin())))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/manage/memberships/{id}/receipt-link", membershipId)
                .header("Authorization", bearer(accessTokenFor(fx.gymB().owner())))).andExpect(status().isNotFound());
        // The member: own receipt only
        String memberToken = bearer(accessTokenFor(member));
        mockMvc.perform(get("/api/v1/me/memberships/{id}/receipt", membershipId).header("Authorization", memberToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/me/memberships/{id}/receipt", membershipId)
                .header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().members().get(1))))).andExpect(status().isNotFound());

        String link = mockMvc.perform(post("/api/v1/me/memberships/{id}/receipt-link", membershipId).header("Authorization", memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expiresAt").exists())
                .andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(link, "$.data.url");
        String path = url.substring(url.indexOf("/api/v1/public/receipts/"));
        String token = path.substring(path.lastIndexOf('/') + 1);

        mockMvc.perform(get(path)).andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF));
        // Altered: another membership id, or a changed signature
        String otherId = token.replaceFirst("^\\d+", String.valueOf(membershipId + 1));
        mockMvc.perform(get("/api/v1/public/receipts/" + otherId)).andExpect(status().isNotFound());
        String badSignature = token.substring(0, token.length() - 1) + (token.endsWith("A") ? "B" : "A");
        mockMvc.perform(get("/api/v1/public/receipts/" + badSignature)).andExpect(status().isNotFound());
        // Expired
        String expired = token.replaceFirst("\\.(\\d+)\\.", ".1000.");
        mockMvc.perform(get("/api/v1/public/receipts/" + expired)).andExpect(status().isNotFound());

        assertThat(output.getAll()).doesNotContain(token.substring(token.lastIndexOf('.') + 1));
    }
}
