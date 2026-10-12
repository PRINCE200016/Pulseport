package com.pulseport.health.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A member's day: what was logged, the estimated calories and whether it can still be edited
 * (the last 7 days, D18). Values are null when nothing was logged. buddyReaction is the Buddy's short
 * template reaction, set only in the answer to a save (spec 4.4 step 5, M5.2).
 */
public record DayLogDto(LocalDate date, Integer steps, Instant sleepStart, Instant sleepEnd, Integer sleepMinutes,
                        Integer waterGlasses, int stepCalories, int workoutCalories, int totalCaloriesBurned,
                        BigDecimal weightKgUsed, List<WorkoutDto> workouts, boolean editable, String buddyReaction) {

    public DayLogDto withBuddyReaction(String reaction) {
        return new DayLogDto(date, steps, sleepStart, sleepEnd, sleepMinutes, waterGlasses, stepCalories, workoutCalories,
                totalCaloriesBurned, weightKgUsed, workouts, editable, reaction);
    }
}
