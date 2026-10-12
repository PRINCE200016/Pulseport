package com.pulseport.health.dto;

import com.pulseport.health.LogSource;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A logged workout; caloriesBurned was calculated when it was saved. buddyReaction is set only in the
 * answer to POST /me/workouts (M5.2).
 */
public record WorkoutDto(Long id, LocalDate date, Long workoutTypeId, String workoutTypeName, int durationMinutes,
                         int caloriesBurned, LogSource source, Instant createdAt, String buddyReaction) {

    public WorkoutDto withBuddyReaction(String reaction) {
        return new WorkoutDto(id, date, workoutTypeId, workoutTypeName, durationMinutes, caloriesBurned, source, createdAt, reaction);
    }
}
