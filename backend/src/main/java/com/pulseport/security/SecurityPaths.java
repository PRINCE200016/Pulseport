package com.pulseport.security;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Set;

/** Path constants and matching shared by the security filters. */
public final class SecurityPaths {

    public static final String AUTH_LOGIN = "/api/v1/auth/login";
    public static final String AUTH_REFRESH = "/api/v1/auth/refresh";
    public static final String AUTH_LOGOUT = "/api/v1/auth/logout";
    public static final String AUTH_FORGOT_PASSWORD = "/api/v1/auth/forgot-password";
    public static final String AUTH_RESET_PASSWORD = "/api/v1/auth/reset-password";
    public static final String AUTH_SET_PASSWORD = "/api/v1/auth/set-password";
    public static final String AUTH_CHANGE_PASSWORD = "/api/v1/auth/change-password";
    public static final String AUTH_ME = "/api/v1/auth/me";

    /**
     * Endpoints that never look at the Authorization header. A stale or expired bearer token sent
     * here (e.g. by an Axios default header) must not turn a refresh or logout into TOKEN_EXPIRED.
     */
    private static final Set<String> BEARER_IGNORED = Set.of(
            "/api/v1/health",
            AUTH_LOGIN, AUTH_REFRESH, AUTH_LOGOUT, AUTH_FORGOT_PASSWORD, AUTH_RESET_PASSWORD, AUTH_SET_PASSWORD);
    private static final Set<String> BEARER_IGNORED_PREFIXES = Set.of("/api/v1/public/", "/api/v1/internal/");

    private SecurityPaths() {}

    /** Request path without the servlet context path. */
    public static String path(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        return uri;
    }

    /** POST targets that create accounts from a QR link (gym registration, member join). */
    public static boolean isPublicRegistration(String path) {
        return path.startsWith("/api/v1/public/gym-registration/") || (path.startsWith("/api/v1/public/join/") && !isPublicEnquiry(path));
    }

    /** POST /public/check-in/{token}/trial: a trial pass holder checks in by QR (D76). */
    public static boolean isPublicTrialCheckIn(String path) {
        return path.startsWith("/api/v1/public/check-in/") && path.endsWith("/trial");
    }

    /** POST /public/join/{branchQrToken}/enquiry: the enquiry form of the public gym page (D79). */
    public static boolean isPublicEnquiry(String path) {
        return path.startsWith("/api/v1/public/join/") && path.endsWith("/enquiry");
    }

    public static boolean ignoresBearerToken(HttpServletRequest request) {
        String path = path(request);
        return BEARER_IGNORED.contains(path) || BEARER_IGNORED_PREFIXES.stream().anyMatch(path::startsWith);
    }
}
