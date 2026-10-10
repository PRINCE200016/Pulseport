package com.pulseport.platform.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Body of PUT /platform/settings. Chat retention is capped at 30 days by BR-18. A new grace period
 * applies to subscriptions recorded afterwards; existing grace end dates are not recalculated.
 */
public record UpdatePlatformSettingsRequest(
        @NotNull @Min(0) @Max(30) Integer gracePeriodDays,
        @NotNull @Min(30) @Max(365) Integer deletionRetentionDays,
        @NotNull @Min(1) @Max(30) Integer chatRetentionDays
) {}
