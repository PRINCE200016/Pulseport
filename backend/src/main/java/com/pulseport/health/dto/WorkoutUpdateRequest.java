package com.pulseport.health.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Body of PUT /me/workouts/{id}; the date of a workout does not change. */
public record WorkoutUpdateRequest(
        @NotNull(message = "Workout type is required") Long workoutTypeId,
        @NotNull(message = "Duration is required")
        @Min(value = 1, message = "Duration must be at least 1 minute")
        @Max(value = 600, message = "Duration must be at most 600 minutes") Integer durationMinutes
) {}
