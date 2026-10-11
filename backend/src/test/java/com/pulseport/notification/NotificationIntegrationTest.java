package com.pulseport.notification;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M4.1: who is told what, at most once, and the read endpoints. */
class NotificationIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private NotificationService notificationService;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;

    private TenantFixture fx;

    @BeforeEach
    void setUp() {
        clearInvocations(emailService);
        fx = createTenantFixture();
    }

    private void cover(Gym gym) {
        gym.setGymCode("T" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase());
        gymRepository.save(gym);
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(5).build());
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(TODAY.minusDays(1)).endDate(TODAY.plusDays(29)).graceEndDate(TODAY.plusDays(36))
                .status(SubscriptionStatus.ACTIVE).amountPaid(new BigDecimal("999.00")).build());
    }

    @Test
    @DisplayName("a new registration notifies that branch's admin and the owner, in-app only")
    void newRegistration() throws Exception {
        mockMvc.perform(post("/api/v1/public/join/{token}", fx.gymA().branch1().branch().getMemberQrToken())
                        .header("X-Forwarded-For", "198.18.77." + (UUID.randomUUID().hashCode() & 0xFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"Neha Joshi\", \"email\": \"%s\", \"phone\": \"9876501234\", \"password\": \"%s\", \"healthDataConsent\": true}"
                                .formatted(unique("neha") + "@example.com", PASSWORD)))
                .andExpect(status().isCreated());

        String admin1 = accessTokenFor(fx.gymA().branch1().admin());
        mockMvc.perform(get("/api/v1/notifications/unread-count").header("Authorization", bearer(admin1)))
                .andExpect(jsonPath("$.data.count").value(1));
        mockMvc.perform(get("/api/v1/notifications").header("Authorization", bearer(admin1)))
                .andExpect(jsonPath("$.data.items[0].type").value("NEW_REGISTRATION"))
                .andExpect(jsonPath("$.data.items[0].message").value(org.hamcrest.Matchers.containsString("Neha Joshi")))
                .andExpect(jsonPath("$.data.items[0].read").value(false));
        mockMvc.perform(get("/api/v1/notifications/unread-count").header("Authorization", bearer(accessTokenFor(fx.gymA().owner()))))
                .andExpect(jsonPath("$.data.count").value(1));
        mockMvc.perform(get("/api/v1/notifications/unread-count").header("Authorization", bearer(accessTokenFor(fx.gymA().branch2().admin()))))
                .andExpect(jsonPath("$.data.count").value(0));
        verify(emailService, times(0)).sendNotification(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("mark one and all as read; another user's notification is 404")
    void readEndpoints() throws Exception {
        User member = fx.gymA().branch1().members().get(0);
        notificationService.notify(member, NotificationType.LOG_REMINDER, "Log today", "Two minutes to log your day.", "TEST:1", false);
        notificationService.notify(member, NotificationType.LOG_REMINDER, "Log today", "Again", "TEST:2", false);
        String token = accessTokenFor(member);

        String body = mockMvc.perform(get("/api/v1/notifications").param("unreadOnly", "true").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].message").value("Again"))
                .andReturn().getResponse().getContentAsString();
        Long first = ((Number) JsonPath.read(body, "$.data.items[1].id")).longValue();

        mockMvc.perform(patch("/api/v1/notifications/{id}/read", first).header("Authorization", bearer(accessTokenFor(fx.gymA().owner()))))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/notifications/{id}/read", first).header("Authorization", bearer(token)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.read").value(true));
        mockMvc.perform(get("/api/v1/me/home").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.unreadNotifications").value(1));
        mockMvc.perform(patch("/api/v1/notifications/read-all").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.updated").value(1));
        mockMvc.perform(get("/api/v1/notifications/unread-count").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.count").value(0));
        mockMvc.perform(get("/api/v1/notifications").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.items", hasSize(2)));
    }

    @Test
    @DisplayName("the same ref_key never creates a second notification or email")
    void dedupe() {
        User owner = fx.gymA().owner();
        assertThat(notificationService.notify(owner, NotificationType.GYM_SUBSCRIPTION_EXPIRY, "t", "m", "DEDUPE:1", true)).isTrue();
        assertThat(notificationService.notify(owner, NotificationType.GYM_SUBSCRIPTION_EXPIRY, "t", "m", "DEDUPE:1", true)).isFalse();
        assertThat(notificationRepository.countByUserIdAndReadFalse(owner.getId())).isEqualTo(1);
        verify(emailService, times(1)).sendNotification(eq(owner.getEmail()), eq("t"), eq("m"));
    }

    @Test
    @DisplayName("gym status changes notify and email the owner; reactivation too")
    void gymStatusChanges() throws Exception {
        Gym gym = fx.gymA().gym();
        cover(gym);
        String admin = accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null));
        mockMvc.perform(patch("/api/v1/platform/gyms/{id}/hold", gym.getId()).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"Payment dispute\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/platform/gyms/{id}/activate", gym.getId()).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        assertThat(gymRepository.findById(gym.getId()).orElseThrow().getStatus()).isEqualTo(GymStatus.ACTIVE);

        List<Notification> owner = notificationRepository.findByUserId(fx.gymA().owner().getId(),
                org.springframework.data.domain.PageRequest.of(0, 10)).getContent();
        assertThat(owner).extracting(Notification::getTitle).containsExactlyInAnyOrder("Service on hold", "Service restored");
        assertThat(owner).allMatch(n -> n.getSentVia() == Notification.Channel.BOTH);
        verify(emailService).sendNotification(eq(fx.gymA().owner().getEmail()), eq("Service on hold"), anyString());
        verify(emailService).sendNotification(eq(fx.gymA().owner().getEmail()), eq("Service restored"), anyString());
    }
}
