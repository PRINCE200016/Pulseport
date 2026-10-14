package com.pulseport.welcome;

import com.pulseport.gym.Gym;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** W3: registering a member or a gym sends the "received" email after commit. */
class WelcomeEmailsIntegrationTest extends IntegrationTestSupport {

    @Test
    void memberJoinSendsTheGymBrandedRequestReceivedEmail() throws Exception {
        TenantFixture fx = createTenantFixture();
        Gym gym = fx.gymA().gym();
        String email = unique("joiner") + "@example.com";
        mockMvc.perform(post("/api/v1/public/join/{t}", fx.gymA().branch1().branch().getMemberQrToken())
                        .header("X-Forwarded-For", "203.0.113." + Math.abs(UUID.randomUUID().hashCode() % 250))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Asha Kulkarni","phone":"9876543210","email":"%s","password":"%s","healthDataConsent":true}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isCreated());

        verify(emailService, timeout(2000)).sendMemberRequestReceived(eq(email), eq("Asha Kulkarni"), eq(gym.getName()),
                eq(fx.gymA().branch1().branch().getName()), isNull(), eq(gym.getGymCode()));
    }

    @Test
    void gymRegistrationSendsTheReceivedEmail() throws Exception {
        String email = unique("owner") + "@example.com";
        String name = unique("Gym");
        registerGym(name, email).andExpect(status().isCreated());

        verify(emailService, timeout(2000)).sendGymRegistrationReceived(eq(email), eq("Asha Kulkarni"), eq(name));
    }
}
