package com.pulseport.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseport.auth.dto.*;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.GlobalExceptionHandler;
import com.pulseport.security.JwtProperties;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.filter.OncePerRequestFilter;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Security filters are disabled here (addFilters = false) and covered by the integration tests,
// so keep them, and their JPA/JWT dependencies, out of this web slice.
@WebMvcTest(controllers = AuthController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AuthService authService;

    @MockBean
    private SetPasswordService setPasswordService;

    @MockBean
    private JwtProperties jwtProperties;

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("POST /api/v1/auth/login sets HttpOnly, Secure, SameSite=Lax cookie and returns accessToken + user summary")
    void loginSetsCookieAndReturnsResponse() throws Exception {
        when(jwtProperties.refreshTtlDays()).thenReturn(30L);

        UserSummaryDto summary = new UserSummaryDto(
                1L, "USR001", "Admin User", "admin@pulseport.com", null, Role.PLATFORM_ADMIN, null, null, "ACTIVE", "en", null, null, null
        );
        LoginResponse loginResponse = new LoginResponse("mock-jwt-access-token", summary, false);
        when(authService.login(any(LoginRequest.class)))
                .thenReturn(new AuthService.LoginAuthResult(loginResponse, "raw-refresh-cookie-value"));

        LoginRequest request = LoginRequest.builder()
                .email("admin@pulseport.com")
                .password("Password123!")
                .build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refreshToken=raw-refresh-cookie-value")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/api/v1/auth")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Secure")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Lax")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("mock-jwt-access-token"))
                .andExpect(jsonPath("$.data.mustChangePassword").value(false))
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist()); // NEVER in body
    }

    @Test
    @DisplayName("POST /api/v1/auth/refresh reads cookie and rotates token")
    void refreshReadsCookie() throws Exception {
        when(jwtProperties.refreshTtlDays()).thenReturn(30L);
        RefreshResponse refreshResponse = new RefreshResponse("new-jwt-access-token");
        when(authService.refresh("incoming-refresh-token"))
                .thenReturn(new AuthService.RefreshAuthResult(refreshResponse, "rotated-refresh-token"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("refreshToken", "incoming-refresh-token")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refreshToken=rotated-refresh-token")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("new-jwt-access-token"))
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist());
    }

    @Test
    @DisplayName("POST /api/v1/auth/logout revokes token and clears cookie")
    void logoutClearsCookie() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(new Cookie("refreshToken", "to-revoke")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(jsonPath("$.success").value(true));

        verify(authService).logout("to-revoke");
    }

    @Test
    @DisplayName("POST /api/v1/auth/forgot-password returns success message")
    void forgotPasswordReturnsSuccess() throws Exception {
        ForgotPasswordRequest request = ForgotPasswordRequest.builder()
                .email("someone@pulseport.com")
                .build();

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("If an account exists with this email, a password reset code has been sent."));

        verify(authService).forgotPassword(any(ForgotPasswordRequest.class));
    }

    @Test
    @DisplayName("POST /api/v1/auth/reset-password delegates to service")
    void resetPasswordDelegates() throws Exception {
        ResetPasswordRequest request = ResetPasswordRequest.builder()
                .email("user@pulseport.com")
                .otp("123456")
                .newPassword("NewSecretPassword123!")
                .build();

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(authService).resetPassword(any(ResetPasswordRequest.class));
    }

    @Test
    @DisplayName("POST /api/v1/auth/change-password delegates with authenticated userId")
    void changePasswordDelegates() throws Exception {
        TenantContext.set(100L, Role.GYM_OWNER, 1L, null);
        when(jwtProperties.refreshTtlDays()).thenReturn(30L);
        when(authService.changePassword(eq(100L), any(ChangePasswordRequest.class)))
                .thenReturn(new AuthService.ChangePasswordResult("new-access", "new-refresh"));

        ChangePasswordRequest request = ChangePasswordRequest.builder()
                .currentPassword("OldSecret123!")
                .newPassword("NewSecret123!")
                .build();

        mockMvc.perform(post("/api/v1/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("new-access"))
                .andExpect(cookie().value("refreshToken", "new-refresh"))
                .andExpect(cookie().httpOnly("refreshToken", true));

        verify(authService).changePassword(eq(100L), any(ChangePasswordRequest.class));
    }

    @Test
    @DisplayName("GET /api/v1/auth/me returns authenticated user details")
    void meReturnsDetails() throws Exception {
        TenantContext.set(200L, Role.MEMBER, 2L, 5L);

        UserSummaryDto summary = new UserSummaryDto(
                200L, "M001", "Member Name", "member@pulseport.com", null, Role.MEMBER, 2L, 5L, "ACTIVE", "en", null, null, null
        );
        when(authService.me(200L)).thenReturn(summary);

        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(200))
                .andExpect(jsonPath("$.data.role").value("MEMBER"));
    }
}
