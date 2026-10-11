package com.pulseport.common;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.BooleanSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Set;

/**
 * Document-level OpenAPI settings: API info, the two security schemes (bearer JWT and the
 * X-Cron-Key header), which operations need which scheme, and the error envelope every error
 * response uses. The spec is served by springdoc in dev only (disabled in prod).
 */
@Configuration
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";
    public static final String CRON_KEY = "cronKey";
    static final String ERROR_SCHEMA = "ErrorResponse";

    /** Endpoints under /api/v1/auth that work without an access token. */
    static final Set<String> PUBLIC_AUTH_PATHS = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password",
            "/api/v1/auth/set-password");

    enum Access { PUBLIC, CRON_KEY, BEARER }

    static Access access(String path) {
        if (path.equals("/api/v1/health") || path.startsWith("/api/v1/public/") || PUBLIC_AUTH_PATHS.contains(path)) {
            return Access.PUBLIC;
        }
        if (path.startsWith("/api/v1/internal/")) {
            return Access.CRON_KEY;
        }
        return Access.BEARER;
    }

    @Bean
    public OpenAPI pulsePortOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("PulsePort API")
                        .version("v1")
                        .description("""
                                Multi-tenant gym management API. Every response uses the envelope \
                                { success, data, message, errorCode, fieldErrors, requestId }. \
                                Access tokens are sent as "Authorization: Bearer <token>"; the refresh \
                                token is an HttpOnly cookie set by /api/v1/auth/login and /refresh."""))
                .components(new Components()
                        .addSecuritySchemes(BEARER, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Access token from POST /api/v1/auth/login (15 minutes)."))
                        .addSecuritySchemes(CRON_KEY, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-Cron-Key")
                                .description("Shared secret of the external scheduler (CRON_SECRET)."))
                        .addSchemas(ERROR_SCHEMA, errorSchema()));
    }

    /** Sets each operation's security and adds the error responses it can return. */
    @Bean
    public OpenApiCustomizer securityAndErrorResponses() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            // springdoc rebuilds the component schemas from the models, dropping the one registered
            // on the base document; register it here, after that, so every error $ref resolves
            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }
            openApi.getComponents().addSchemas(ERROR_SCHEMA, errorSchema());
            openApi.getPaths().forEach((path, item) -> item.readOperations().forEach(operation -> {
                Access access = access(path);
                switch (access) {
                    case PUBLIC -> operation.setSecurity(List.of());
                    case CRON_KEY -> operation.setSecurity(List.of(new SecurityRequirement().addList(CRON_KEY)));
                    case BEARER -> operation.setSecurity(List.of(new SecurityRequirement().addList(BEARER)));
                }
                addErrorResponses(operation, access);
            }));
        };
    }

    private static void addErrorResponses(Operation operation, Access access) {
        ApiResponses responses = operation.getResponses() == null ? new ApiResponses() : operation.getResponses();
        // springdoc infers responses from the exception handler; replace them with the documented set.
        responses.keySet().removeIf(code -> code.startsWith("4") || code.startsWith("5"));
        if (access == Access.BEARER) {
            responses.addApiResponse("401", error("TOKEN_INVALID or TOKEN_EXPIRED: missing, invalid or expired access token."));
            responses.addApiResponse("403", error("FORBIDDEN (wrong role), PASSWORD_CHANGE_REQUIRED, or a gym status code "
                    + "(GYM_BLOCKED, GYM_ON_HOLD, GYM_PENDING_DELETION)."));
        } else if (access == Access.CRON_KEY) {
            responses.addApiResponse("401", error("INVALID_CREDENTIALS: missing or wrong X-Cron-Key."));
        }
        responses.addApiResponse("default", error("Any other error (e.g. VALIDATION_ERROR 400, NOT_FOUND 404, "
                + "INVALID_STATUS_TRANSITION 422, RATE_LIMITED 429, INTERNAL_ERROR 500); see errorCode."));
        operation.setResponses(responses);
    }

    private static ApiResponse error(String description) {
        return new ApiResponse()
                .description(description)
                .content(new Content().addMediaType("application/json",
                        new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + ERROR_SCHEMA))));
    }

    @SuppressWarnings("rawtypes")
    private static Schema errorSchema() {
        Schema<?> fieldError = new ObjectSchema()
                .addProperty("field", new StringSchema())
                .addProperty("message", new StringSchema());
        return new ObjectSchema()
                .description("Error envelope. errorCode values are listed in spec section 9.2.")
                .addProperty("success", new BooleanSchema().example(false))
                .addProperty("message", new StringSchema())
                .addProperty("errorCode", new StringSchema().example("VALIDATION_ERROR"))
                .addProperty("fieldErrors", new ArraySchema().items(fieldError))
                .addProperty("requestId", new StringSchema());
    }
}
