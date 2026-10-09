package com.pulseport.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

/**
 * Configuration properties for JWT handling.
 *
 * <p>Values are read from {@code application.yml} (and therefore from the
 * environment variables {@code JWT_SECRET}, {@code JWT_ACCESS_TTL_MIN},
 * {@code JWT_REFRESH_TTL_DAYS}).</p>
 */
@Validated
@ConfigurationProperties(prefix = "pulseport.jwt")
public record JwtProperties(

        /** Base64‑encoded HMAC secret (at least 32 bytes when decoded). */
        @NotBlank String secret,

        /** Access‑token TTL in minutes. */
        @Positive long accessTtlMin,

        /** Refresh‑token TTL in days (used by {@link RefreshTokenService}). */
        @Positive long refreshTtlDays
) {}
