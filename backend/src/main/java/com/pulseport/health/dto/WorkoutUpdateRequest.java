package com.pulseport.health.dto;

import com.pulseport.health.BodyPart;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Set;

/**
 * Body of PUT /me/workouts/{id}; the date of a workout does not change. D91: workoutTypeId may be
 * left out (the type is then kept, or derived from the body parts); bodyParts, effort and exercises
 * left out (null) keep what was saved, an empty list clears them.
 */
public record WorkoutUpdateRequest(
        Long workoutTypeId,
        @NotNull(message = "Duration is required")
        @Min(value = 1, message = "Duration must be at least 1 minute")
        @Max(value = 600, message = "Duration must be at most 600 minutes") Integer durationMinutes,
        Set<@NotNull BodyPart> bodyParts,
        @Min(value = 1, message = "Effort is 1 to 5") @Max(value = 5, message = "Effort is 1 to 5") Integer effort,
        @Size(max = 20, message = "At most 20 exercises") List<@Valid @NotNull ExerciseLogRequest> exercises
) {

    /** The pre-D91 body: type and duration only. */
    public WorkoutUpdateRequest(Long workoutTypeId, Integer durationMinutes) {
        this(workoutTypeId, durationMinutes, null, null, null);
    }
}
