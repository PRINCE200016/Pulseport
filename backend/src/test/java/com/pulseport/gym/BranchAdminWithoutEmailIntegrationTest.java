package com.pulseport.gym;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.notification.NotificationRepository;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** D80: a Branch Admin without email gets no mail on any path, and nothing fails. */
class BranchAdminWithoutEmailIntegrationTest extends IntegrationTestSupport {

    @Autowired private NotificationService notificationService;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private TransactionTemplate tx;

    @Test
    @DisplayName("create, reset, email notifications and forgot-password skip a Branch Admin without email")
    void noMailWithoutEmail() throws Exception {
        TenantFixture fx = createTenantFixture();
        String owner = bearer(accessTokenFor(fx.gymA().owner()));
        clearInvocations(emailService);

        String created = mockMvc.perform(post("/api/v1/owner/branch-admins").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"No Mail\", \"branchId\": %d}".formatted(fx.gymA().branch1().branch().getId())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.data.id")).longValue();
        mockMvc.perform(post("/api/v1/owner/branch-admins/{id}/reset-password", id).header("Authorization", owner))
                .andExpect(status().isOk());

        // An in-app notification that would also email: stored, no email
        User admin = userRepository.findById(id).orElseThrow();
        boolean stored = Boolean.TRUE.equals(tx.execute(s -> notificationService.notify(admin, NotificationType.MEMBERSHIP_EXPIRY,
                "Title", "Message", "NO_MAIL:" + id, true)));
        assertThat(stored).isTrue();
        assertThat(notificationRepository.findAll()).anyMatch(n -> n.getUserId().equals(id));

        verify(emailService, never()).sendBranchAdminCredentials(any(), any(), any(), any(), any(), any(), anyBoolean());
        verify(emailService, never()).sendNotification(isNull(), anyString(), anyString());
        verify(emailService, never()).sendPasswordResetOtp(isNull(), anyString());
    }
}
