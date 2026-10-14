package com.pulseport.platform;

import com.pulseport.auth.User;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Every Platform Admin endpoint refuses every other role (403) and anonymous callers (401). */
class PlatformRoleMatrixIntegrationTest extends IntegrationTestSupport {

    private record Endpoint(HttpMethod method, String path, String body) {}

    private static final List<Endpoint> PLATFORM_ENDPOINTS = List.of(
            new Endpoint(HttpMethod.GET, "/api/v1/platform/dashboard", null),
            new Endpoint(HttpMethod.GET, "/api/v1/platform/ai-usage", null),
            new Endpoint(HttpMethod.GET, "/api/v1/platform/gyms", null),
            new Endpoint(HttpMethod.GET, "/api/v1/platform/gyms/1", null),
            new Endpoint(HttpMethod.PATCH, "/api/v1/platform/gyms/1/approve", "{\"planId\": 1, \"startDate\": \"2026-11-01\"}"),
            new Endpoint(HttpMethod.PATCH, "/api/v1/platform/gyms/1/reject", "{\"reason\": \"x\"}"),
            new Endpoint(HttpMethod.PATCH, "/api/v1/platform/gyms/1/hold", "{\"reason\": \"x\"}"),
            new Endpoint(HttpMethod.PATCH, "/api/v1/platform/gyms/1/block", "{\"reason\": \"x\"}"),
            new Endpoint(HttpMethod.PATCH, "/api/v1/platform/gyms/1/activate", null),
            new Endpoint(HttpMethod.GET, "/api/v1/platform/gyms/1/export", null),
            new Endpoint(HttpMethod.PATCH, "/api/v1/platform/gyms/1/schedule-deletion", null),
            new Endpoint(HttpMethod.PATCH, "/api/v1/platform/gyms/1/cancel-deletion", null),
            new Endpoint(HttpMethod.DELETE, "/api/v1/platform/gyms/1", "{\"confirmName\": \"x\"}"),
            new Endpoint(HttpMethod.GET, "/api/v1/platform/gyms/1/subscriptions", null),
            new Endpoint(HttpMethod.POST, "/api/v1/platform/gyms/1/subscriptions", "{\"planId\": 1, \"amountPaid\": 1}"),
            new Endpoint(HttpMethod.GET, "/api/v1/platform/renewals-due", null),
            new Endpoint(HttpMethod.GET, "/api/v1/platform/subscription-plans", null),
            new Endpoint(HttpMethod.POST, "/api/v1/platform/subscription-plans", "{}"),
            new Endpoint(HttpMethod.PUT, "/api/v1/platform/subscription-plans/1", "{}"),
            new Endpoint(HttpMethod.PATCH, "/api/v1/platform/subscription-plans/1/status", "{\"active\": false}"),
            new Endpoint(HttpMethod.GET, "/api/v1/platform/settings", null),
            new Endpoint(HttpMethod.PUT, "/api/v1/platform/settings", "{}"),
            new Endpoint(HttpMethod.GET, "/api/v1/platform/settings/registration-qr", null),
            new Endpoint(HttpMethod.GET, "/api/v1/platform/audit-logs", null),
            new Endpoint(HttpMethod.GET, "/api/v1/platform/buddy-templates", null),
            new Endpoint(HttpMethod.GET, "/api/v1/platform/buddy-templates/1", null),
            new Endpoint(HttpMethod.POST, "/api/v1/platform/buddy-templates", "{}"),
            new Endpoint(HttpMethod.PUT, "/api/v1/platform/buddy-templates/1", "{}"),
            new Endpoint(HttpMethod.DELETE, "/api/v1/platform/buddy-templates/1", null));

    @Test
    @DisplayName("gym owner, branch admin and member get 403 FORBIDDEN on every /platform endpoint; anonymous 401")
    void nonPlatformRolesAreRefused() throws Exception {
        TenantFixture fx = createTenantFixture();
        List<User> callers = List.of(fx.gymA().owner(), fx.gymA().branch1().admin(), fx.gymA().branch1().members().get(0));
        List<String> tokens = new java.util.ArrayList<>();
        for (User caller : callers) {
            tokens.add(bearer(accessTokenFor(caller)));
        }

        for (Endpoint endpoint : PLATFORM_ENDPOINTS) {
            for (String token : tokens) {
                var call = request(endpoint.method(), endpoint.path()).header("Authorization", token);
                if (endpoint.body() != null) {
                    call.contentType(MediaType.APPLICATION_JSON).content(endpoint.body());
                }
                mockMvc.perform(call)
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
            }
            var anonymous = request(endpoint.method(), endpoint.path());
            if (endpoint.body() != null) {
                anonymous.contentType(MediaType.APPLICATION_JSON).content(endpoint.body());
            }
            mockMvc.perform(anonymous).andExpect(status().isUnauthorized());
        }
    }
}
