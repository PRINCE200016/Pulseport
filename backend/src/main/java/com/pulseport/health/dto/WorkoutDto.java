package com.pulseport.health.dto;

import com.pulseport.health.BodyPart;
import com.pulseport.health.LogSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A logged workout; caloriesBurned was calculated when it was saved. buddyReaction is Pulsy's reply
 * when the workout was just added (M5.2), else null. D91: effort (1-5 or null), the body parts trained
 * and the exercises done (empty for older and synced workouts).
 */
public record WorkoutDto(Long id, LocalDate date, Long workoutTypeId, String workoutTypeName, int durationMinutes,
                         int caloriesBurned, LogSource source, Instant createdAt, String buddyReaction, Integer effort,
                         List<BodyPart> bodyParts, List<ExerciseEntry> exercises) {

    /** An exercise of the session with the catalogue names; sets, reps and weightKg may be null. */
    public record ExerciseEntry(Long exerciseId, String name, String nameHi, BodyPart bodyPart, Integer sets, Integer reps,
                                BigDecimal weightKg) {}

    public WorkoutDto(Long id, LocalDate date, Long workoutTypeId, String workoutTypeName, int durationMinutes, int caloriesBurned,
                      LogSource source, Instant createdAt) {
        this(id, date, workoutTypeId, workoutTypeName, durationMinutes, caloriesBurned, source, createdAt, null, null, List.of(), List.of());
    }

    public WorkoutDto withBuddyReaction(String reaction) {
        return new WorkoutDto(id, date, workoutTypeId, workoutTypeName, durationMinutes, caloriesBurned, source, createdAt, reaction,
                effort, bodyParts, exercises);
    }
}
