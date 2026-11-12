package com.pulseport.health.dto;

import com.pulseport.health.BodyPart;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Body of POST /me/workouts. D91: workoutTypeId is optional (cardio-only sessions count as cardio
 * machines, others as general weight training, for calories); bodyParts, effort and exercises are
 * optional; planDone also ticks that day's plan workout (D78) when the member has a plan.
 */
public record WorkoutRequest(
        @NotNull(message = "Date is required") LocalDate date,
        Long workoutTypeId,
        @NotNull(message = "Duration is required")
        @Min(value = 1, message = "Duration must be at least 1 minute")
        @Max(value = 600, message = "Duration must be at most 600 minutes") Integer durationMinutes,
        Set<@NotNull BodyPart> bodyParts,
        @Min(value = 1, message = "Effort is 1 to 5") @Max(value = 5, message = "Effort is 1 to 5") Integer effort,
        @Size(max = 20, message = "At most 20 exercises") List<@Valid @NotNull ExerciseLogRequest> exercises,
        Boolean planDone
) {

    /** The pre-D91 body: type, duration and date only. */
    public WorkoutRequest(LocalDate date, Long workoutTypeId, Integer durationMinutes) {
        this(date, workoutTypeId, durationMinutes, null, null, null, null);
    }
}
