package com.pulseport.health.dto;

import com.pulseport.health.LogSource;

import java.time.Instant;
import java.time.LocalDate;

/** A logged workout; caloriesBurned was calculated when it was saved. */
public record WorkoutDto(Long id, LocalDate date, Long workoutTypeId, String workoutTypeName, int durationMinutes,
                         int caloriesBurned, LogSource source, Instant createdAt) {}
