package com.pulseport.member.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** The member's daily goals; also the body of PUT /me/goals. */
public record GoalsDto(
        @NotNull(message = "Step goal is required")
        @Min(value = 1000, message = "Step goal must be at least 1000") @Max(value = 100000, message = "Step goal must be at most 100000")
        Integer stepGoal,
        @NotNull(message = "Sleep goal is required")
        @Min(value = 180, message = "Sleep goal must be at least 180 minutes") @Max(value = 720, message = "Sleep goal must be at most 720 minutes")
        Integer sleepGoalMinutes,
        @NotNull(message = "Water goal is required")
        @Min(value = 1, message = "Water goal must be at least 1 glass") @Max(value = 30, message = "Water goal must be at most 30 glasses")
        Integer waterGoal
) {}
