package com.pulseport.auth;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.gym.Branch;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * End-to-end auth behaviour against PostgreSQL: login ordering, phone login, OTP lifecycle,
 * forced password change. Covers the Stage 1 review fixes.
 */
class AuthFlowIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private PasswordResetOtpRepository otpRepository;

    // ── Login, refresh, logout ────────────────────────────────────────────────────

    @Test
    @DisplayName("email login returns access token, user summary and an HttpOnly Secure SameSite=Lax refresh cookie")
    void loginSuccess() throws Exception {
        User member = activeMember();

        login(member.getEmail(), PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.email").value(member.getEmail()))
                .andExpect(jsonPath("$.data.mustChangePassword").value(false))
                .andExpect(cookie().httpOnly("refreshToken", true))
                .andExpect(cookie().secure("refreshToken", true))
                .andExpect(cookie().sameSite("refreshToken", "Lax"))
                .andExpect(cookie().path("refreshToken", "/api/v1/auth"));
    }

    @Test
    @DisplayName("refresh rotates the cookie; replaying the old cookie revokes the whole session family (D9)")
    void refreshRotationAndTheftDetection() throws Exception {
        User member = activeMember();
        Cookie first = login(member.getEmail(), PASSWORD).andReturn().getResponse().getCookie("refreshToken");

        Cookie second = mockMvc.perform(post("/api/v1/auth/refresh").cookie(first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn().getResponse().getCookie("refreshToken");
        assertThat(second.getValue()).isNotEqualTo(first.getValue());

        // Replay of the rotated-out cookie: rejected, and the current cookie is revoked as well.
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(first))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"));
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(second))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"));
    }

    @Test
    @DisplayName("after logout the refresh cookie no longer works")
    void logoutRevokesRefreshToken() throws Exception {
        User member = activeMember();
        Cookie refresh = login(member.getEmail(), PASSWORD).andReturn().getResponse().getCookie("refreshToken");

        mockMvc.perform(post("/api/v1/auth/logout").cookie(refresh))
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge("refreshToken", 0));
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"));
    }

    // ── Fix 1: password first, then status ────────────────────────────────────────

    @Test
    @DisplayName("unknown account and wrong password both return 401 INVALID_CREDENTIALS envelope")
    void unknownAndWrongPasswordAreIndistinguishable() throws Exception {
        Gym gym = createGym(GymStatus.ACTIVE);
        Branch branch = createBranch(gym);
        User member = createUser(Role.MEMBER, gym.getId(), branch.getId(), "ACTIVE", null);

        login("nobody-" + member.getEmail(), PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.requestId").exists());

        login(member.getEmail(), "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("PENDING / REJECTED / INACTIVE are revealed only after a correct password")
    void accountStatusOnlyAfterCorrectPassword() throws Exception {
        Gym gym = createGym(GymStatus.ACTIVE);
        Branch branch = createBranch(gym);
        User pending = createUser(Role.MEMBER, gym.getId(), branch.getId(), "PENDING", null);
        User rejected = createUser(Role.MEMBER, gym.getId(), branch.getId(), "REJECTED", null);
        rejected.setRejectionReason("Not a member of this branch");
        userRepository.save(rejected);
        User inactive = createUser(Role.MEMBER, gym.getId(), branch.getId(), "INACTIVE", null);

        for (User user : List.of(pending, rejected, inactive)) {
            login(user.getEmail(), "wrong-password")
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
        }

        login(pending.getEmail(), PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_PENDING"));
        login(rejected.getEmail(), PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_REJECTED"))
                .andExpect(jsonPath("$.message").value("Not a member of this branch"));
        login(inactive.getEmail(), PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_INACTIVE"));
    }

    @Test
    @DisplayName("users of a BLOCKED gym cannot log in; ON_HOLD gym users can")
    void blockedGymCannotLogIn() throws Exception {
        Gym blocked = createGym(GymStatus.BLOCKED);
        User blockedOwner = createUser(Role.GYM_OWNER, blocked.getId(), null, "ACTIVE", null);
        Gym onHold = createGym(GymStatus.ON_HOLD);
        User onHoldOwner = createUser(Role.GYM_OWNER, onHold.getId(), null, "ACTIVE", null);

        login(blockedOwner.getEmail(), PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("GYM_BLOCKED"));
        login(onHoldOwner.getEmail(), PASSWORD)
                .andExpect(status().isOk());
    }

    // ── Fix 2: phone login ────────────────────────────────────────────────────────

    @Test
    @DisplayName("phone used by exactly one account logs in; shared phone returns 400 PHONE_LOGIN_AMBIGUOUS")
    void phoneLogin() throws Exception {
        Gym gymA = createGym(GymStatus.ACTIVE);
        Gym gymB = createGym(GymStatus.ACTIVE);
        Branch branchA = createBranch(gymA);
        Branch branchB = createBranch(gymB);

        String uniquePhone = "91" + (System.nanoTime() % 100_000_000L);
        createUser(Role.MEMBER, gymA.getId(), branchA.getId(), "ACTIVE", uniquePhone);
        login(uniquePhone, PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());

        String sharedPhone = "92" + (System.nanoTime() % 100_000_000L);
        createUser(Role.MEMBER, gymA.getId(), branchA.getId(), "ACTIVE", sharedPhone);
        createUser(Role.MEMBER, gymB.getId(), branchB.getId(), "ACTIVE", sharedPhone);
        login(sharedPhone, PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("PHONE_LOGIN_AMBIGUOUS"))
                .andExpect(jsonPath("$.message").value("Multiple accounts use this phone number. Please log in with your email."));
    }

    // ── Fixes 3 + 4: HMAC OTP lifecycle ───────────────────────────────────────────

    @Test
    @DisplayName("OTP is stored as HMAC, never in plain text")
    void otpStoredAsHmac() throws Exception {
        User user = activeMember();
        String otp = requestOtp(user.getEmail());

        PasswordResetOtp stored = otpRepository.findAll().stream()
                .filter(o -> o.getEmail().equals(user.getEmail()))
                .findFirst().orElseThrow();
        assertThat(stored.getOtpHash()).hasSize(64).doesNotContain(otp);
    }

    @Test
    @DisplayName("a new forgot-password request invalidates all earlier unused OTPs")
    void newRequestInvalidatesPreviousOtps() throws Exception {
        User user = activeMember();
        String first = requestOtp(user.getEmail());
        String second = requestOtp(user.getEmail());

        if (!first.equals(second)) { // 1-in-900k chance the codes collide
            resetPassword(user.getEmail(), first, "Brand-New-Pass-1")
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
        }
        resetPassword(user.getEmail(), second, "Brand-New-Pass-1")
                .andExpect(status().isOk());

        login(user.getEmail(), "Brand-New-Pass-1").andExpect(status().isOk());
    }

    @Test
    @DisplayName("a successfully used OTP is marked used and can never be reused")
    void usedOtpCannotBeReused() throws Exception {
        User user = activeMember();
        String otp = requestOtp(user.getEmail());

        resetPassword(user.getEmail(), otp, "First-New-Pass-1").andExpect(status().isOk());
        resetPassword(user.getEmail(), otp, "Second-New-Pass-2")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));

        assertThat(otpRepository.findAll().stream()
                .filter(o -> o.getEmail().equals(user.getEmail()))
                .allMatch(PasswordResetOtp::isUsed)).isTrue();
        login(user.getEmail(), "First-New-Pass-1").andExpect(status().isOk());
        login(user.getEmail(), "Second-New-Pass-2").andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("failed OTP attempts are persisted; after max attempts even the right code is refused")
    void failedAttemptsArePersisted() throws Exception {
        User user = activeMember();
        String otp = requestOtp(user.getEmail());
        String wrong = otp.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 5; i++) {
            resetPassword(user.getEmail(), wrong, "Brand-New-Pass-1").andExpect(status().isUnauthorized());
        }
        PasswordResetOtp stored = otpRepository.findAll().stream()
                .filter(o -> o.getEmail().equals(user.getEmail()))
                .findFirst().orElseThrow();
        assertThat(stored.getAttempts()).isEqualTo(5);

        resetPassword(user.getEmail(), otp, "Brand-New-Pass-1")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Too many failed attempts. Please request a new code"));
    }

    @Test
    @DisplayName("an expired OTP is refused even when the code is correct")
    void expiredOtpRefused() throws Exception {
        User user = activeMember();
        String otp = requestOtp(user.getEmail());

        PasswordResetOtp stored = otpRepository.findAll().stream()
                .filter(o -> o.getEmail().equals(user.getEmail()))
                .findFirst().orElseThrow();
        stored.setExpiresAt(java.time.Instant.now().minusSeconds(60));
        otpRepository.save(stored);

        resetPassword(user.getEmail(), otp, "Brand-New-Pass-1")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("Reset code has expired"));
        login(user.getEmail(), PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("forgot-password gives the same response for unknown emails and sends nothing")
    void forgotPasswordUnknownEmail() throws Exception {
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\"}".formatted(unique("ghost") + "@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("If an account exists with this email, a password reset code has been sent."));
        verify(emailService, never()).sendPasswordResetOtp(anyString(), anyString());
    }

    // ── Stage 2 item 6: must-change-password ──────────────────────────────────────

    @Test
    @DisplayName("mcp=true blocks other endpoints; change-password issues a working token and refresh cookie")
    void mustChangePasswordFlow() throws Exception {
        Gym gym = createGym(GymStatus.ACTIVE);
        User owner = createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null);
        owner.setMustChangePassword(true);
        userRepository.save(owner);

        MvcResult loginResult = login(owner.getEmail(), PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mustChangePassword").value(true))
                .andReturn();
        String token = JsonPath.read(loginResult.getResponse().getContentAsString(), "$.data.accessToken");
        Cookie oldRefresh = loginResult.getResponse().getCookie("refreshToken");

        mockMvc.perform(get("/api/v1/test/tenant-probe/users").header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.errorCode").value("PASSWORD_CHANGE_REQUIRED"));
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(owner.getEmail()));

        MvcResult changed = mockMvc.perform(post("/api/v1/auth/change-password")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"%s\",\"newPassword\":\"Changed-Pass-77\"}".formatted(PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("refreshToken"))
                .andReturn();
        String newToken = JsonPath.read(changed.getResponse().getContentAsString(), "$.data.accessToken");
        Cookie newRefresh = changed.getResponse().getCookie("refreshToken");

        mockMvc.perform(get("/api/v1/test/tenant-probe/users").header("Authorization", bearer(newToken)))
                .andExpect(status().isOk());
        // The cookie issued with the new password keeps the session alive; the old one is revoked.
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(newRefresh)).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(oldRefresh))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"));
    }

    @Test
    @DisplayName("refresh and logout ignore a stale or garbage Authorization header")
    void refreshIgnoresStaleBearer() throws Exception {
        User user = activeMember();
        Cookie refresh = login(user.getEmail(), PASSWORD).andReturn().getResponse().getCookie("refreshToken");

        MvcResult refreshed = mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Authorization", "Bearer expired.or.garbage")
                        .cookie(refresh))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer expired.or.garbage")
                        .cookie(refreshed.getResponse().getCookie("refreshToken")))
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge("refreshToken", 0));
    }

    // ── helpers ───────────────────────────────────────────────────────────────────

    private User activeMember() {
        Gym gym = createGym(GymStatus.ACTIVE);
        Branch branch = createBranch(gym);
        return createUser(Role.MEMBER, gym.getId(), branch.getId(), "ACTIVE", null);
    }

    private String requestOtp(String email) throws Exception {
        clearInvocations(emailService);
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\"}".formatted(email)))
                .andExpect(status().isOk());
        ArgumentCaptor<String> otp = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetOtp(eq(email), otp.capture());
        return otp.getValue();
    }

    private ResultActions resetPassword(String email, String otp, String newPassword) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"otp\":\"%s\",\"newPassword\":\"%s\"}".formatted(email, otp, newPassword)));
    }
}
