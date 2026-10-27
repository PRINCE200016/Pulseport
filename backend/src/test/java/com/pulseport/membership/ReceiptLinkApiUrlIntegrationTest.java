package com.pulseport.membership;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** D70: with API_PUBLIC_URL set, signed receipt links point at the backend host (the Android app opens them in the browser). */
@TestPropertySource(properties = "app.api-public-url=https://api.example.test/")
class ReceiptLinkApiUrlIntegrationTest extends IntegrationTestSupport {

    @Autowired private MembershipPlanRepository planRepository;

    @Test
    @DisplayName("the receipt link uses app.api-public-url when it is set")
    void linkOnApiHost() throws Exception {
        TenantFixture fx = createTenantFixture();
        subscribeGym(fx.gymA().gym());
        User member = fx.gymA().branch1().members().get(0);
        MembershipPlan plan = planRepository.save(MembershipPlan.builder().gymId(member.getGymId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(new BigDecimal("1500")).build());
        String owner = bearer(accessTokenFor(fx.gymA().owner()));
        String assigned = mockMvc.perform(post("/api/v1/manage/members/{id}/memberships", member.getId()).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"planId\": %d, \"amount\": 1500}".formatted(plan.getId())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long membershipId = ((Number) JsonPath.read(assigned, "$.data.id")).longValue();

        String link = mockMvc.perform(post("/api/v1/manage/memberships/{id}/receipt-link", membershipId).header("Authorization", owner))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(link, "$.data.url")).startsWith("https://api.example.test/api/v1/public/receipts/");
    }
}
