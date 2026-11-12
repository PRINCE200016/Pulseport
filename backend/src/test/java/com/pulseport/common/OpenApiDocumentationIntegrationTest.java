package com.pulseport.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseport.support.IntegrationTestSupport;
import io.swagger.v3.oas.annotations.Operation;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Keeps the OpenAPI document complete: every /api/v1 endpoint is documented with a summary and a
 * tag, carries the right security scheme and documents its error responses. A copy of the spec is
 * written to target/openapi.json.
 */
class OpenApiDocumentationIntegrationTest extends IntegrationTestSupport {

    /** Every API endpoint ("METHOD path"); a new endpoint must be added here deliberately. */
    private static final Set<String> ENDPOINTS = Set.of(
            "GET /api/v1/health",
            "POST /api/v1/auth/login",
            "POST /api/v1/auth/refresh",
            "POST /api/v1/auth/logout",
            "POST /api/v1/auth/forgot-password",
            "POST /api/v1/auth/reset-password",
            "POST /api/v1/auth/change-password",
            "GET /api/v1/auth/me",
            "GET /api/v1/public/gym-registration/{token}",
            "POST /api/v1/public/gym-registration/{token}",
            "GET /api/v1/public/subscription-plans",
            "GET /api/v1/platform/dashboard",
            "GET /api/v1/platform/gyms",
            "GET /api/v1/platform/gyms/{gymId}",
            "PATCH /api/v1/platform/gyms/{gymId}/approve",
            "PATCH /api/v1/platform/gyms/{gymId}/reject",
            "PATCH /api/v1/platform/gyms/{gymId}/hold",
            "PATCH /api/v1/platform/gyms/{gymId}/block",
            "PATCH /api/v1/platform/gyms/{gymId}/activate",
            "GET /api/v1/platform/gyms/{gymId}/subscriptions",
            "POST /api/v1/platform/gyms/{gymId}/subscriptions",
            "GET /api/v1/platform/renewals-due",
            "GET /api/v1/platform/settings",
            "PUT /api/v1/platform/settings",
            "GET /api/v1/platform/settings/registration-qr",
            "GET /api/v1/platform/subscription-plans",
            "POST /api/v1/platform/subscription-plans",
            "PUT /api/v1/platform/subscription-plans/{id}",
            "PATCH /api/v1/platform/subscription-plans/{id}/status",
            "GET /api/v1/platform/audit-logs",
            "GET /api/v1/owner/subscription",
            // M2.1
            "GET /api/v1/owner/gym",
            "PUT /api/v1/owner/gym",
            "GET /api/v1/owner/branches",
            "POST /api/v1/owner/branches",
            "GET /api/v1/owner/branches/{id}",
            "PUT /api/v1/owner/branches/{id}",
            "PUT /api/v1/owner/branches/{id}/location",
            "PATCH /api/v1/owner/branches/{id}/status",
            "PATCH /api/v1/owner/branches/{id}/settings",
            "GET /api/v1/owner/branch-admins",
            "POST /api/v1/owner/branch-admins",
            "GET /api/v1/owner/branch-admins/{id}",
            "PUT /api/v1/owner/branch-admins/{id}",
            "PATCH /api/v1/owner/branch-admins/{id}/status",
            "POST /api/v1/owner/branch-admins/{id}/reset-password",
            "GET /api/v1/manage/branches/{id}/qr",
            "GET /api/v1/manage/branches/{id}/qr-poster",
            "GET /api/v1/manage/branches/{id}/checkin-qr",
            "GET /api/v1/manage/branches/{id}/checkin-poster",
            // M2.2
            "POST /api/v1/auth/set-password",
            "GET /api/v1/owner/membership-plans",
            "POST /api/v1/owner/membership-plans",
            "PUT /api/v1/owner/membership-plans/{id}",
            "PATCH /api/v1/owner/membership-plans/{id}/status",
            "GET /api/v1/manage/membership-plans",
            // M2.3
            "GET /api/v1/public/join/{branchQrToken}",
            "POST /api/v1/public/join/{branchQrToken}",
            "GET /api/v1/manage/approvals",
            "PATCH /api/v1/manage/approvals/{memberId}/approve",
            "PATCH /api/v1/manage/approvals/{memberId}/reject",
            // M2.4
            "GET /api/v1/manage/members",
            "GET /api/v1/manage/members/{id}",
            "PUT /api/v1/manage/members/{id}",
            "PATCH /api/v1/manage/members/{id}/status",
            "GET /api/v1/manage/members/{id}/memberships",
            "POST /api/v1/manage/members/{memberId}/freeze",
            "POST /api/v1/manage/members/{memberId}/unfreeze",
            "GET /api/v1/manage/members/{memberId}/freezes",
            "GET /api/v1/manage/trainers",
            "POST /api/v1/manage/trainers",
            "PUT /api/v1/manage/trainers/{id}",
            "GET /api/v1/manage/pt-packages",
            "POST /api/v1/owner/pt-packages",
            "PUT /api/v1/owner/pt-packages/{id}",
            "GET /api/v1/manage/members/{memberId}/pt-packages",
            "POST /api/v1/manage/members/{memberId}/pt-packages",
            "POST /api/v1/manage/member-pt-packages/{id}/sessions",
            "GET /api/v1/manage/trainers/summary",
            "GET /api/v1/me/pt-packages",
            "GET /api/v1/manage/staff-members",
            "POST /api/v1/owner/staff-members",
            "PUT /api/v1/owner/staff-members/{id}",
            "POST /api/v1/manage/staff-members/{id}/check-in",
            "POST /api/v1/manage/staff-members/{id}/check-out",
            "PUT /api/v1/manage/staff-members/{id}/days/{date}",
            "DELETE /api/v1/manage/staff-members/{id}/days/{date}",
            "GET /api/v1/manage/staff-members/{id}/days",
            "GET /api/v1/owner/staff-payroll",
            "GET /api/v1/owner/staff-payroll/export",
            "GET /api/v1/owner/money",
            "GET /api/v1/owner/money/export",
            "GET /api/v1/manage/classes",
            "POST /api/v1/manage/classes",
            "PUT /api/v1/manage/classes/{id}",
            "GET /api/v1/manage/classes/week",
            "GET /api/v1/manage/classes/{id}/roster",
            "PATCH /api/v1/manage/class-bookings/{id}",
            "GET /api/v1/me/classes",
            "POST /api/v1/me/classes/{id}/book",
            "POST /api/v1/me/class-bookings/{id}/cancel",
            "GET /api/v1/manage/plan-templates",
            "POST /api/v1/manage/plan-templates",
            "PUT /api/v1/manage/plan-templates/{id}",
            "GET /api/v1/manage/members/{memberId}/plans",
            "POST /api/v1/manage/members/{memberId}/plans",
            "DELETE /api/v1/manage/members/{memberId}/plans/{kind}",
            "GET /api/v1/me/plans",
            "GET /api/v1/me/referrals",
            "GET /api/v1/manage/referrals",
            "GET /api/v1/manage/referrals/summary",
            "PUT /api/v1/owner/referral-settings",
            "GET /api/v1/me/health-sync",
            "POST /api/v1/me/health-sync",
            "POST /api/v1/me/health-sync/device",
            "DELETE /api/v1/me/health-sync/device",
            "POST /api/v1/device/health-sync",
            "POST /api/v1/manage/members/{id}/memberships",
            "POST /api/v1/manage/members/{id}/memberships/renew-same",
            "GET /api/v1/manage/members/{id}/memberships/renew-same/preview",
            "PATCH /api/v1/manage/memberships/{id}/cancel",
            "GET /api/v1/manage/renewals-due",
            // M2.5
            "GET /api/v1/manage/members/import/template",
            "POST /api/v1/manage/members/import",
            "POST /api/v1/manage/members/import/check",
            "GET /api/v1/manage/memberships/{id}/receipt",
            "POST /api/v1/manage/memberships/{id}/receipt-link",
            "GET /api/v1/me/memberships/{id}/receipt",
            "POST /api/v1/me/memberships/{id}/receipt-link",
            "GET /api/v1/public/receipts/{token}",
            "POST /api/v1/public/check-in/{checkinToken}/trial",
            "GET /api/v1/manage/enquiries/{id}/trial-visits",
            "PUT /api/v1/me/plans/workout/done",
            "DELETE /api/v1/me/plans/workout/done",
            "GET /api/v1/manage/members/{memberId}/plans/workout/completion",
            // Member app v3 (D87, D89)
            "GET /api/v1/me/game",
            "GET /api/v1/me/plans/workout/completion",
            // Post-workout quick log and balance (D91, D92)
            "GET /api/v1/me/exercises",
            "GET /api/v1/me/workouts/suggest",
            "GET /api/v1/me/workouts/balance",
            "GET /api/v1/manage/members/{id}/workouts/balance",
            // Platform gym directory (D96) and member reports (D97)
            "GET /api/v1/platform/gyms/{gymId}/branches/{branchId}/join-qr",
            "GET /api/v1/platform/gyms/{gymId}/branches/{branchId}/join-qr-poster",
            "GET /api/v1/me/reports",
            "GET /api/v1/me/reports/{id}",
            "GET /api/v1/me/reports/{id}/pdf",
            "POST /api/v1/me/reports/{id}/pdf-link",
            "GET /api/v1/public/reports/{token}",
            "GET /api/v1/me/reports/settings",
            "PUT /api/v1/me/reports/settings",
            "POST /api/v1/public/join/{branchQrToken}/enquiry",
            "GET /api/v1/manage/members/import/errors/{id}",
            // Round 3 (D83-D85)
            "GET /api/v1/owner/expenses",
            "POST /api/v1/owner/expenses",
            "PUT /api/v1/owner/expenses/{id}",
            "DELETE /api/v1/owner/expenses/{id}",
            "GET /api/v1/owner/monthly-report",
            "PUT /api/v1/owner/monthly-report",
            "GET /api/v1/push/config",
            "PUT /api/v1/push/subscriptions",
            "DELETE /api/v1/push/subscriptions",
            // M3.1
            "GET /api/v1/platform/workout-types",
            "POST /api/v1/platform/workout-types",
            "PUT /api/v1/platform/workout-types/{id}",
            // M3.2
            "GET /api/v1/me/home",
            "GET /api/v1/me/profile",
            "PUT /api/v1/me/profile",
            "PUT /api/v1/me/settings",
            "GET /api/v1/me/goals",
            "PUT /api/v1/me/goals",
            "GET /api/v1/me/membership",
            "GET /api/v1/me/workout-types",
            "GET /api/v1/me/logs/daily",
            "PUT /api/v1/me/logs/daily/{date}",
            "POST /api/v1/me/workouts",
            "PUT /api/v1/me/workouts/{id}",
            "DELETE /api/v1/me/workouts/{id}",
            "GET /api/v1/me/weights",
            "POST /api/v1/me/weights",
            "GET /api/v1/me/progress",
            // M3.3
            "GET /api/v1/manage/members/{id}/health",
            // M4.1
            "GET /api/v1/notifications",
            "GET /api/v1/notifications/unread-count",
            "PATCH /api/v1/notifications/{id}/read",
            "PATCH /api/v1/notifications/read-all",
            // M4.3
            "GET /api/v1/manage/dashboard",
            // M5.1
            "GET /api/v1/me/badges",
            "GET /api/v1/me/weekly-summary",
            // M5.2
            "GET /api/v1/platform/buddy-templates",
            "POST /api/v1/platform/buddy-templates",
            "GET /api/v1/platform/buddy-templates/{id}",
            "PUT /api/v1/platform/buddy-templates/{id}",
            "DELETE /api/v1/platform/buddy-templates/{id}",
            // M5.4
            "GET /api/v1/manage/inactive-members",
            "GET /api/v1/manage/announcements",
            "POST /api/v1/manage/announcements",
            "DELETE /api/v1/manage/announcements/{id}",
            "GET /api/v1/manage/enquiries",
            "GET /api/v1/manage/enquiries/summary",
            "GET /api/v1/manage/enquiries/{id}",
            "POST /api/v1/manage/enquiries",
            "PUT /api/v1/manage/enquiries/{id}",
            "POST /api/v1/manage/enquiries/{id}/notes",
            "PATCH /api/v1/manage/enquiries/{id}/status",
            "POST /api/v1/manage/enquiries/{id}/trial",
            "GET /api/v1/manage/whatsapp/summary",
            "GET /api/v1/manage/whatsapp/lists/{kind}",
            "POST /api/v1/manage/whatsapp/sends",
            "GET /api/v1/manage/whatsapp/templates",
            "PUT /api/v1/manage/whatsapp/templates/{kind}/{language}",
            "GET /api/v1/me/announcements",
            "POST /api/v1/manage/attendance/check-in",
            "PATCH /api/v1/manage/attendance/{id}/check-out",
            "GET /api/v1/manage/attendance",
            "GET /api/v1/me/attendance",
            "POST /api/v1/me/check-in",
            "GET /api/v1/manage/attendance/at-risk",
            "GET /api/v1/me/attendance/current",
            "POST /api/v1/me/attendance/punch-in",
            "POST /api/v1/me/attendance/punch-out",
            "GET /api/v1/manage/attendance/summary",
            "GET /api/v1/manage/attendance/inside",
            "GET /api/v1/manage/attendance/not-coming",
            // M5.3
            "POST /api/v1/me/buddy/chat",
            "GET /api/v1/me/buddy/messages",
            "DELETE /api/v1/me/buddy/messages",
            "GET /api/v1/me/buddy/usage",
            "GET /api/v1/me/weekly-recap",
            // M5.5
            "POST /api/v1/owner/members/{id}/transfer",
            "GET /api/v1/owner/transfers",
            // Add-ons
            "POST /api/v1/manage/members",
            "POST /api/v1/platform/gyms",
            "POST /api/v1/platform/settings/test-email",
            // M6.1
            "GET /api/v1/owner/reports/{type}",
            "GET /api/v1/platform/ai-usage",
            // M6.2
            "GET /api/v1/me/data-export",
            "GET /api/v1/me/delete-request",
            "POST /api/v1/me/delete-request",
            "GET /api/v1/manage/delete-requests",
            "PATCH /api/v1/manage/delete-requests/{id}/approve",
            "PATCH /api/v1/manage/delete-requests/{id}/reject",
            "GET /api/v1/platform/gyms/{gymId}/export",
            "PATCH /api/v1/platform/gyms/{gymId}/schedule-deletion",
            "PATCH /api/v1/platform/gyms/{gymId}/cancel-deletion",
            "DELETE /api/v1/platform/gyms/{gymId}",
            // M6.3
            "PUT /api/v1/owner/gym/logo",
            "DELETE /api/v1/owner/gym/logo",
            // M6.5
            "GET /api/v1/staff-buddy/brief",
            "POST /api/v1/staff-buddy/chat",
            "GET /api/v1/staff-buddy/messages",
            "DELETE /api/v1/staff-buddy/messages",
            "GET /api/v1/staff-buddy/usage",
            "PUT /api/v1/staff-buddy/consent",
            // Add-on W1
            "GET /api/v1/owner/gym-page",
            "PUT /api/v1/owner/gym-page",
            "POST /api/v1/owner/gym-page/photos",
            "PATCH /api/v1/owner/gym-page/photos/{id}",
            "PUT /api/v1/owner/gym-page/photos/order",
            "DELETE /api/v1/owner/gym-page/photos/{id}",
            "POST /api/v1/internal/jobs/daily");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    private JsonNode spec() throws Exception {
        String json = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Path out = Path.of("target", "openapi.json");
        Files.createDirectories(out.getParent());
        Files.writeString(out, json);
        return new ObjectMapper().readTree(json);
    }

    private static Map<String, JsonNode> operations(JsonNode spec) {
        Map<String, JsonNode> operations = new java.util.TreeMap<>();
        spec.get("paths").fields().forEachRemaining(path -> path.getValue().fields().forEachRemaining(op ->
                operations.put(op.getKey().toUpperCase() + " " + path.getKey(), op.getValue())));
        return operations;
    }

    @Test
    void documentsExactlyTheKnownEndpoints() throws Exception {
        Set<String> documented = new TreeSet<>(operations(spec()).keySet());
        documented.removeIf(key -> key.contains("/api/v1/test/"));

        assertThat(documented).containsExactlyInAnyOrderElementsOf(ENDPOINTS);
    }

    @Test
    void everyControllerMethodHasAnOperationAnnotation() {
        List<String> missing = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMapping.getHandlerMethods().entrySet()) {
            HandlerMethod method = entry.getValue();
            boolean apiEndpoint = entry.getKey().getPatternValues().stream().anyMatch(p -> p.startsWith("/api/v1/"));
            boolean testProbe = method.getBeanType().getName().contains("IntegrationTestSupport");
            if (apiEndpoint && !testProbe && !method.hasMethodAnnotation(Operation.class)) {
                missing.add(method.toString());
            }
        }
        assertThat(missing).isEmpty();
    }

    @Test
    void everyOperationHasASummaryTagAndErrorResponses() throws Exception {
        operations(spec()).forEach((key, op) -> {
            if (key.contains("/api/v1/test/")) {
                return;
            }
            assertThat(op.path("summary").asText()).as("summary of %s", key).isNotBlank();
            assertThat(op.path("tags")).as("tags of %s", key).isNotEmpty();
            assertThat(op.path("responses").has("default")).as("default error response of %s", key).isTrue();
            assertThat(op.at("/responses/default/content/application~1json/schema/$ref").asText())
                    .isEqualTo("#/components/schemas/ErrorResponse");
        });
    }

    @Test
    void appliesTheRightSecuritySchemePerEndpoint() throws Exception {
        JsonNode spec = spec();
        assertThat(spec.at("/components/securitySchemes/bearerAuth/scheme").asText()).isEqualTo("bearer");
        assertThat(spec.at("/components/securitySchemes/cronKey/name").asText()).isEqualTo("X-Cron-Key");
        assertThat(spec.at("/info/title").asText()).isEqualTo("SYNO API");

        operations(spec).forEach((key, op) -> {
            if (key.contains("/api/v1/test/")) {
                return;
            }
            String path = key.substring(key.indexOf(' ') + 1);
            JsonNode security = op.path("security");
            switch (OpenApiConfig.access(path)) {
                case PUBLIC -> assertThat(security).as("security of %s", key).isEmpty();
                case CRON_KEY -> {
                    assertThat(security.at("/0").has("cronKey")).as("security of %s", key).isTrue();
                    assertThat(op.path("responses").has("401")).isTrue();
                }
                case BEARER -> {
                    assertThat(security.at("/0").has("bearerAuth")).as("security of %s", key).isTrue();
                    assertThat(op.path("responses").has("401")).as("401 of %s", key).isTrue();
                    assertThat(op.path("responses").has("403")).as("403 of %s", key).isTrue();
                }
            }
        });
        // Spot checks, so a broken classifier cannot pass silently
        assertThat(OpenApiConfig.access("/api/v1/auth/me")).isEqualTo(OpenApiConfig.Access.BEARER);
        assertThat(OpenApiConfig.access("/api/v1/auth/login")).isEqualTo(OpenApiConfig.Access.PUBLIC);
        assertThat(OpenApiConfig.access("/api/v1/platform/dashboard")).isEqualTo(OpenApiConfig.Access.BEARER);
    }

    @Test
    void everySchemaReferenceResolves() throws Exception {
        JsonNode spec = spec();
        Set<String> missing = new TreeSet<>();
        collectRefs(spec, missing);
        missing.removeIf(ref -> !spec.at(ref.substring(1)).isMissingNode());
        assertThat(missing).as("$ref targets missing from the document").isEmpty();
    }

    private static void collectRefs(JsonNode node, Set<String> refs) {
        if (node.has("$ref")) {
            refs.add(node.get("$ref").asText());
        }
        node.elements().forEachRemaining(child -> collectRefs(child, refs));
    }

    /** springdoc names schemas by simple class name and silently merges equal names (e.g. two "Usage"). */
    @Test
    void apiRecordsHaveUniqueSchemaNames() throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(Record.class));
        Map<String, List<String>> byName = new java.util.TreeMap<>();
        for (var candidate : scanner.findCandidateComponents("com.pulseport")) {
            Class<?> type = Class.forName(candidate.getBeanClassName());
            if (!type.getName().contains(".dto.")) {
                continue;
            }
            io.swagger.v3.oas.annotations.media.Schema schema =
                    type.getAnnotation(io.swagger.v3.oas.annotations.media.Schema.class);
            String name = schema != null && !schema.name().isBlank() ? schema.name() : type.getSimpleName();
            byName.computeIfAbsent(name, k -> new ArrayList<>()).add(type.getName());
        }
        byName.values().removeIf(types -> types.size() < 2);
        assertThat(byName).as("records sharing an OpenAPI schema name; add @Schema(name = ...)").isEmpty();
    }

    @Test
    void cronKeyHeaderIsNotDuplicatedAsAParameter() throws Exception {
        JsonNode daily = spec().at("/paths/~1api~1v1~1internal~1jobs~1daily/post");
        daily.path("parameters").forEach(p -> assertThat(p.path("name").asText()).isNotEqualTo("X-Cron-Key"));
    }
}
