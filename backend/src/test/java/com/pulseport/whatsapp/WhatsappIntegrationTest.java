package com.pulseport.whatsapp;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.MemberProfileRepository;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.11 WhatsApp one-tap reminders: lists, messages, sends, templates, scope, roles and the plan feature. */
class WhatsappIntegrationTest extends IntegrationTestSupport {

    private static final String URL = "/api/v1/manage/whatsapp";

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private MemberProfileRepository profileRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private String owner;
    private String admin1;
    private LocalDate today;
    private MembershipPlan plan;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.WHATSAPP_TOOLS, PlanFeature.ENQUIRIES);
        subscribeGym(fx.gymB().gym(), PlanFeature.WHATSAPP_TOOLS);
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        admin1 = bearer(accessTokenFor(fx.gymA().branch1().admin()));
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
        plan = planRepository.save(MembershipPlan.builder().gymId(fx.gymA().gym().getId()).accessType(AccessType.ALL_BRANCHES)
                .name("Monthly").durationDays(30).price(BigDecimal.TEN).build());
    }

    private User member(TenantFixture.BranchData branch, int i, String name, String phone, String uiLanguage) {
        User u = branch.members().get(i);
        u.setFullName(name);
        u.setPhone(phone);
        u.setUiLanguage(uiLanguage);
        return userRepository.save(u);
    }

    private MemberMembership membership(User u, LocalDate end, MembershipStatus status) {
        return membershipRepository.save(MemberMembership.builder().gymId(u.getGymId()).branchId(u.getBranchId()).memberId(u.getId())
                .planId(plan.getId()).startDate(end.minusDays(29)).endDate(end).status(status).build());
    }

    private void birthday(User u, LocalDate dob) {
        profileRepository.save(MemberProfile.builder().userId(u.getId()).gymId(u.getGymId()).branchId(u.getBranchId())
                .dateOfBirth(dob).healthDataConsent(true).build());
    }

    private ResultActions list(String token, String kind, String... params) throws Exception {
        var request = get(URL + "/lists/{kind}", kind).header("Authorization", token);
        for (int i = 0; i + 1 < params.length; i += 2) request = request.param(params[i], params[i + 1]);
        return mockMvc.perform(request);
    }

    private ResultActions send(String token, String kind, Long targetId, String refKey) throws Exception {
        return mockMvc.perform(post(URL + "/sends").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\": \"%s\", \"targetId\": %d, \"refKey\": \"%s\"}".formatted(kind, targetId, refKey)));
    }

    @Test
    @DisplayName("renewals due: the message is written in the member's language; opening WhatsApp is recorded once per occasion")
    void renewalsAndSends() throws Exception {
        User rahul = member(fx.gymA().branch1(), 0, "Rahul Sharma", "9876543210", "en");
        User priya = member(fx.gymA().branch1(), 1, "Priya Patil", "9876543211", "hi");
        MemberMembership m = membership(rahul, today.plusDays(3), MembershipStatus.ACTIVE);
        membership(priya, today.plusDays(5), MembershipStatus.ACTIVE);

        String body = list(owner, "RENEWAL_DUE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].name").value("Rahul Sharma"))
                .andExpect(jsonPath("$.data.items[0].phone").value("9876543210"))
                .andExpect(jsonPath("$.data.items[0].language").value("ENGLISH"))
                .andExpect(jsonPath("$.data.items[0].message", containsString("Hi Rahul, your Monthly membership at " + fx.gymA().gym().getName())))
                .andExpect(jsonPath("$.data.items[0].sentAt").doesNotExist())
                .andExpect(jsonPath("$.data.items[1].language").value("HINDI"))
                .andExpect(jsonPath("$.data.items[1].message", containsString("नमस्ते Priya")))
                .andReturn().getResponse().getContentAsString();
        String refKey = JsonPath.read(body, "$.data.items[0].refKey");
        assertThat(refKey).isEqualTo("m" + m.getId() + "-" + today.plusDays(3));

        // Staff can switch the language for everyone in the list
        list(owner, "RENEWAL_DUE", "language", "HINDI").andExpect(jsonPath("$.data.items[0].message", containsString("नमस्ते Rahul")));

        send(admin1, "RENEWAL_DUE", rahul.getId(), refKey).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sentByName").value(fx.gymA().branch1().admin().getFullName()));
        send(owner, "RENEWAL_DUE", rahul.getId(), refKey).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sentByName").value(fx.gymA().branch1().admin().getFullName()));
        list(owner, "RENEWAL_DUE")
                .andExpect(jsonPath("$.data.items[0].sentAt").exists())
                .andExpect(jsonPath("$.data.items[0].sentByName").value(fx.gymA().branch1().admin().getFullName()))
                .andExpect(jsonPath("$.data.items[1].sentAt").doesNotExist());
        assertThat(auditLogRepository.findAll()).extracting(AuditLog::getAction).contains("WHATSAPP_REMINDER_SENT");
    }

    @Test
    @DisplayName("expired lists only the latest lapsed membership of members not renewed; birthdays today, with 29 Feb handled")
    void expiredAndBirthdays() throws Exception {
        User lapsed = member(fx.gymA().branch1(), 0, "Lapsed Lata", "9876543210", "en");
        membership(lapsed, today.minusDays(40), MembershipStatus.EXPIRED);
        membership(lapsed, today.minusDays(10), MembershipStatus.EXPIRED);
        User renewed = member(fx.gymA().branch1(), 1, "Renewed Ravi", "9876543211", "en");
        membership(renewed, today.minusDays(5), MembershipStatus.EXPIRED);
        membership(renewed, today.plusDays(25), MembershipStatus.ACTIVE);

        list(owner, "EXPIRED")
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].name").value("Lapsed Lata"))
                .andExpect(jsonPath("$.data.items[0].days").value(10))
                .andExpect(jsonPath("$.data.items[0].message", containsString("we miss you")));

        User bday = member(fx.gymA().branch2(), 0, "Birthday Bina", "9876543212", "en");
        birthday(bday, today.minusYears(30));
        birthday(fx.gymA().branch2().members().get(1), today.minusYears(30).plusDays(1));
        list(owner, "BIRTHDAY")
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].refKey").value("y" + today.getYear()))
                .andExpect(jsonPath("$.data.items[0].message", containsString("Happy birthday, Birthday!")));
        // A Branch Admin of branch 1 sees neither branch 2's birthday nor can message it
        list(admin1, "BIRTHDAY").andExpect(jsonPath("$.data.items", hasSize(0)));
        send(admin1, "BIRTHDAY", bday.getId(), "y" + today.getYear()).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("summary counts each list; enquiry follow-ups use the enquiry list and its feature")
    void summaryAndFollowUps() throws Exception {
        membership(member(fx.gymA().branch1(), 0, "Due Dev", "9876543210", "en"), today.plusDays(2), MembershipStatus.ACTIVE);
        mockMvc.perform(post("/api/v1/manage/enquiries").header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                .content("{\"branchId\": %d, \"name\": \"Lead Lalit\", \"phone\": \"9876500000\", \"source\": \"WALK_IN\", \"nextFollowUp\": \"%s\"}"
                        .formatted(fx.gymA().branch1().branch().getId(), today))).andExpect(status().isCreated());

        mockMvc.perform(get(URL + "/summary").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.counts.RENEWAL_DUE").value(1))
                .andExpect(jsonPath("$.data.counts.FOLLOW_UP").value(1))
                .andExpect(jsonPath("$.data.followUpsAvailable").value(true));
        String body = list(owner, "FOLLOW_UP")
                .andExpect(jsonPath("$.data.items[0].name").value("Lead Lalit"))
                .andExpect(jsonPath("$.data.items[0].message", containsString("(" + fx.gymA().branch1().branch().getName() + ")")))
                .andReturn().getResponse().getContentAsString();
        Integer enquiryId = JsonPath.read(body, "$.data.items[0].targetId");
        send(owner, "FOLLOW_UP", enquiryId.longValue(), "f" + today).andExpect(status().isOk());

        // Gym B has WhatsApp tools but no enquiries: follow-ups are simply not available
        String ownerB = bearer(accessTokenFor(fx.gymB().owner()));
        mockMvc.perform(get(URL + "/summary").header("Authorization", ownerB))
                .andExpect(jsonPath("$.data.counts.FOLLOW_UP").value(0))
                .andExpect(jsonPath("$.data.followUpsAvailable").value(false));
        list(ownerB, "FOLLOW_UP").andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
        // ...and cannot record a send for gym A's member
        send(ownerB, "RENEWAL_DUE", fx.gymA().branch1().members().get(0).getId(), "m1-x").andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("the owner edits a template: placeholders checked, used in lists, blank goes back to the default; admins cannot edit")
    void templates() throws Exception {
        membership(member(fx.gymA().branch1(), 0, "Rahul Sharma", "9876543210", "en"), today.plusDays(3), MembershipStatus.ACTIVE);
        String path = URL + "/templates/RENEWAL_DUE/ENGLISH";

        mockMvc.perform(put(path).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\": \"Hey {name}, pay {amount}\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("body"))
                .andExpect(jsonPath("$.fieldErrors[0].message", containsString("{amount}")));
        mockMvc.perform(put(path).header("Authorization", admin1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\": \"Hey {name}\"}")).andExpect(status().isForbidden());
        mockMvc.perform(put(path).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\": \"Hey {name}, {plan} ends {date}. Team {gym}\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.custom").value(true));

        list(admin1, "RENEWAL_DUE").andExpect(jsonPath("$.data.items[0].message", containsString("Hey Rahul, Monthly ends")));
        mockMvc.perform(get(URL + "/templates").header("Authorization", admin1))
                .andExpect(jsonPath("$.data.templates", hasSize(10)))
                .andExpect(jsonPath("$.data.placeholders", hasItem("name")));

        mockMvc.perform(put(path).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON).content("{\"body\": \"  \"}"))
                .andExpect(jsonPath("$.data.custom").value(false))
                .andExpect(jsonPath("$.data.body", containsString("Renew at the front desk")));
        assertThat(auditLogRepository.findAll()).extracting(AuditLog::getAction).contains("WHATSAPP_TEMPLATE_UPDATED");
    }

    @Test
    @DisplayName("without WHATSAPP_TOOLS every call is 403 FEATURE_NOT_IN_PLAN; members have no access; bad input is a field error")
    void gateRolesAndValidation() throws Exception {
        subscribeGym(fx.gymA().gym(), PlanFeature.ENQUIRIES);
        list(owner, "RENEWAL_DUE").andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
        mockMvc.perform(get(URL + "/templates").header("Authorization", owner)).andExpect(status().isForbidden());

        subscribeGym(fx.gymA().gym(), PlanFeature.WHATSAPP_TOOLS);
        String member = bearer(accessTokenFor(fx.gymA().branch1().members().get(0)));
        list(member, "RENEWAL_DUE").andExpect(status().isForbidden());
        list(owner, "RENEWAL_DUE", "days", "91").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("days"));
        send(owner, "RENEWAL_DUE", fx.gymA().branch1().members().get(0).getId(), "bad key!")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("refKey"));
        // Another gym's branch filter never widens the scope
        list(owner, "INACTIVE", "branchId", String.valueOf(fx.gymB().branch1().branch().getId())).andExpect(status().isNotFound());
        list(owner, "INACTIVE").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].message", everyItem(not(containsString("{")))));
        List<Long> gymBMembers = fx.gymB().branch1().members().stream().map(User::getId).toList();
        String body = list(owner, "INACTIVE", "size", "100").andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(body, "$.data.items[*].targetId");
        assertThat(ids.stream().map(Integer::longValue)).doesNotContainAnyElementsOf(gymBMembers);
    }
}
