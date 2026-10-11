package com.pulseport.health.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** Body of POST /me/workouts. */
public record WorkoutRequest(
        @NotNull(message = "Date is required") LocalDate date,
        @NotNull(message = "Workout type is required") Long workoutTypeId,
        @NotNull(message = "Duration is required")
        @Min(value = 1, message = "Duration must be at least 1 minute")
        @Max(value = 600, message = "Duration must be at most 600 minutes") Integer durationMinutes
) {}
