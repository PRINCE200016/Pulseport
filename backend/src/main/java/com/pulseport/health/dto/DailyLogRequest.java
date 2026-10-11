package com.pulseport.health.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.OffsetDateTime;

/**
 * Body of PUT /me/logs/daily/{date}: replaces steps, sleep and water for that day (null clears a
 * value). Sleep is either sleepStart and sleepEnd (minutes are then calculated) or sleepMinutes.
 */
public record DailyLogRequest(
        @Min(value = 0, message = "Steps cannot be negative") @Max(value = 100000, message = "Steps must be at most 100000") Integer steps,
        OffsetDateTime sleepStart,
        OffsetDateTime sleepEnd,
        @Min(value = 0, message = "Sleep cannot be negative") @Max(value = 1440, message = "Sleep must be at most 1440 minutes") Integer sleepMinutes,
        @Min(value = 0, message = "Water cannot be negative") @Max(value = 30, message = "Water must be at most 30 glasses") Integer waterGlasses
) {}
