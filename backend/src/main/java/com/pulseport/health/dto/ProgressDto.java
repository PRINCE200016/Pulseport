package com.pulseport.health.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

/**
 * Progress over a range ending today. averages are over logged days only (days with a daily log
 * or a workout); goalDays counts the days a goal was met.
 */
public record ProgressDto(String range, LocalDate from, LocalDate to, List<DayPoint> days, Averages averages,
                          GoalDays goalDays, List<WeightDto> weights) {

    @Schema(name = "ProgressDayPoint")
    public record DayPoint(LocalDate date, boolean logged, Integer steps, Integer sleepMinutes, Integer waterGlasses,
                           int caloriesBurned, int workoutMinutes) {}

    public record Averages(int loggedDays, Integer steps, Integer sleepMinutes, Integer waterGlasses, Integer caloriesBurned,
                           Integer workoutMinutes) {}

    public record GoalDays(int steps, int sleep, int water) {}
}
