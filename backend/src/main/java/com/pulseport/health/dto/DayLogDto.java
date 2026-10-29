package com.pulseport.health.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A member's day: what was logged, the estimated calories and whether it can still be edited
 * (the last 7 days, D18). Values are null when nothing was logged. buddyReaction is Pulsy's reply to a
 * save (M5.2); null when reading a day. stepsFromPhone/sleepFromPhone say the value came from the Android
 * app; restingHeartRate and activeCalories come only from the phone (M7.12). mood is 1 (low) to 5 (great),
 * null when not logged (D88).
 */
public record DayLogDto(LocalDate date, Integer steps, Instant sleepStart, Instant sleepEnd, Integer sleepMinutes,
                        Integer waterGlasses, int stepCalories, int workoutCalories, int totalCaloriesBurned,
                        BigDecimal weightKgUsed, List<WorkoutDto> workouts, boolean editable, String buddyReaction,
                        boolean stepsFromPhone, boolean sleepFromPhone, Integer restingHeartRate, Integer activeCalories,
                        Integer mood) {

    public DayLogDto withBuddyReaction(String reaction) {
        return new DayLogDto(date, steps, sleepStart, sleepEnd, sleepMinutes, waterGlasses, stepCalories, workoutCalories,
                totalCaloriesBurned, weightKgUsed, workouts, editable, reaction, stepsFromPhone, sleepFromPhone, restingHeartRate,
                activeCalories, mood);
    }
}
