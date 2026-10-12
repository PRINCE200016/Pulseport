package com.pulseport.health.dto;

import java.time.LocalDate;

/**
 * Numbers of one week, Monday to Sunday in the gym timezone (no AI). For the current week, to is
 * today. averages are over logged days only, as in /me/progress; goalDays counts days a goal was met.
 */
public record WeeklySummaryDto(String week, LocalDate from, LocalDate to, int loggedDays, long totalSteps, int workouts,
                               int workoutMinutes, int caloriesBurned, ProgressDto.Averages averages,
                               ProgressDto.GoalDays goalDays, int currentStreak, int longestStreak) {}
