package com.pulseport.auth;

import com.pulseport.auth.dto.*;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.security.JwtProperties;
import com.pulseport.security.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Authentication and session management endpoints")
public class AuthController {

    public static final String REFRESH_COOKIE_NAME = "refreshToken";
    private static final String FALLBACK_REFRESH_COOKIE_NAME = "refresh_token";

    private final AuthService authService;
    private final SetPasswordService setPasswordService;
    private final JwtProperties jwtProperties;

    @PostMapping("/login")
    @PreAuthorize("permitAll()")
    @Operation(summary = "User login with email or phone and password")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                            HttpServletResponse response) {
        AuthService.LoginAuthResult result = authService.login(request);
        setRefreshTokenCookie(response, result.rawRefreshToken());
        return ApiResponse.success(result.response(), "Login successful");
    }

    @PostMapping("/refresh")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Rotate refresh token and issue new access token")
    public ApiResponse<RefreshResponse> refresh(HttpServletRequest request,
                                               HttpServletResponse response) {
        String rawToken = extractRefreshTokenCookie(request);
        AuthService.RefreshAuthResult result = authService.refresh(rawToken);
        setRefreshTokenCookie(response, result.rawRefreshToken());
        return ApiResponse.success(result.response(), "Token refreshed successfully");
    }

    @PostMapping("/logout")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Logout user and revoke refresh token")
    public ApiResponse<Void> logout(HttpServletRequest request,
                                    HttpServletResponse response) {
        String rawToken = extractRefreshTokenCookie(request);
        authService.logout(rawToken);
        clearRefreshTokenCookie(response);
        return ApiResponse.success(null, "Logged out successfully");
    }

    @PostMapping("/forgot-password")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Request password reset OTP")
    public ApiResponse<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.forgotPassword(request);
        return ApiResponse.success(null, "If an account exists with this email, a password reset code has been sent.");
    }

    @PostMapping("/reset-password")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Reset password using OTP")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ApiResponse.success(null, "Password reset successfully");
    }

    @PostMapping("/set-password")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Set a password from a single-use link",
            description = "For accounts created without a password (imported members, staff). The link is valid for 72 hours "
                    + "and works once; an unknown, used or expired link is VALIDATION_ERROR on the token field. "
                    + "Signs the user out everywhere; the user then logs in with the new password.")
    public ApiResponse<Void> setPassword(@Valid @RequestBody SetPasswordRequest request) {
        setPasswordService.setPassword(request.token(), request.password());
        return ApiResponse.success(null, "Password set. You can now log in.");
    }

    @PostMapping("/change-password")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Change password for authenticated user")
    public ApiResponse<ChangePasswordResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                                              HttpServletResponse response) {
        Long userId = getCurrentUserId();
        AuthService.ChangePasswordResult result = authService.changePassword(userId, request);
        setRefreshTokenCookie(response, result.rawRefreshToken());
        return ApiResponse.success(new ChangePasswordResponse(result.accessToken()), "Password changed successfully");
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get current authenticated user summary")
    public ApiResponse<UserSummaryDto> me() {
        Long userId = getCurrentUserId();
        UserSummaryDto userSummary = authService.me(userId);
        return ApiResponse.success(userSummary);
    }

    // ────────────────────────────────────────────────────────────────────────────
    // Cookie & User extraction helpers
    // ────────────────────────────────────────────────────────────────────────────

    private void setRefreshTokenCookie(HttpServletResponse response, String rawRefreshToken) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, rawRefreshToken)
                .httpOnly(true)
                .secure(true)
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(jwtProperties.refreshTtlDays() * 24L * 3600L)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void clearRefreshTokenCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(true)
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private String extractRefreshTokenCookie(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (REFRESH_COOKIE_NAME.equals(cookie.getName()) || FALLBACK_REFRESH_COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private Long getCurrentUserId() {
        Long userId = TenantContext.getUserId();
        if (userId != null) {
            return userId;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() != null) {
            if (auth.getPrincipal() instanceof Long id) {
                return id;
            }
            if (auth.getName() != null) {
                try {
                    return Long.parseLong(auth.getName());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        throw new BusinessException(ErrorCode.FORBIDDEN, "Authentication required");
    }
}
