package com.pulseport.health.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A member's day: what was logged, the estimated calories and whether it can still be edited
 * (the last 7 days, D18). Values are null when nothing was logged.
 */
public record DayLogDto(LocalDate date, Integer steps, Instant sleepStart, Instant sleepEnd, Integer sleepMinutes,
                        Integer waterGlasses, int stepCalories, int workoutCalories, int totalCaloriesBurned,
                        BigDecimal weightKgUsed, List<WorkoutDto> workouts, boolean editable) {}
