package com.pulseport.platform;

import com.pulseport.auth.User;
import com.pulseport.notification.EmailDeliveryException;
import com.pulseport.notification.EmailMessage;
import com.pulseport.notification.EmailSender;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Add-on: POST /platform/settings/test-email sends to the calling admin only and reports the provider's reason. */
@TestPropertySource(properties = "pulseport.mail.brevo.api-key=" + TestEmailIntegrationTest.API_KEY)
class TestEmailIntegrationTest extends IntegrationTestSupport {

    static final String API_KEY = "xkeysib-test-secret-0123456789";
    private static final String TEST_EMAIL = "/api/v1/platform/settings/test-email";

    @MockBean private EmailSender emailSender;
    @Autowired private TestEmailService testEmailService;

    private User admin;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        reset(emailSender);
        testEmailService.reset();
        admin = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);
        token = accessTokenFor(admin);
    }

    private ResultActions send(String accessToken) throws Exception {
        return mockMvc.perform(post(TEST_EMAIL).header("Authorization", bearer(accessToken)));
    }

    @Test
    @DisplayName("delivered: sent to the admin's own address, recipient masked in the response")
    void delivered() throws Exception {
        send(token).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.delivered").value(true))
                .andExpect(jsonPath("$.data.provider").value("LOGGING"))
                .andExpect(jsonPath("$.data.to").value(admin.getEmail().charAt(0) + "***@example.com"))
                .andExpect(jsonPath("$.data.reason").doesNotExist());
        ArgumentCaptor<EmailMessage> message = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender).send(message.capture());
        assertThat(message.getValue().to()).isEqualTo(admin.getEmail());
    }

    @Test
    @DisplayName("not delivered: the provider's reason, never the API key")
    void notDelivered() throws Exception {
        doThrow(new EmailDeliveryException("Brevo did not accept the email to a***@example.com: HTTP 401 (unauthorized) key "
                + API_KEY)).when(emailSender).send(any());
        send(token).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.delivered").value(false))
                .andExpect(jsonPath("$.data.reason").value(containsString("HTTP 401 (unauthorized)")))
                .andExpect(jsonPath("$.data.reason").value(not(containsString(API_KEY))))
                .andExpect(jsonPath("$.data.to").doesNotExist());
    }

    @Test
    @DisplayName("rate limited to 5 per hour per admin")
    void rateLimited() throws Exception {
        for (int i = 0; i < 5; i++) {
            send(token).andExpect(status().isOk());
        }
        send(token).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"));
        // Another admin has their own budget
        send(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("only the Platform Admin may send a test email")
    void roleMatrix() throws Exception {
        TenantFixture fx = createTenantFixture();
        for (User user : List.of(fx.gymA().owner(), fx.gymA().branch1().admin(), fx.gymA().branch1().members().get(0))) {
            send(accessTokenFor(user)).andExpect(status().isForbidden());
        }
        mockMvc.perform(post(TEST_EMAIL)).andExpect(status().isUnauthorized());
    }
}
