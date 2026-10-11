package com.pulseport.health.dto;

import com.pulseport.member.FitnessGoal;

import java.time.LocalDate;
import java.util.List;

/**
 * A member's activity as staff see it (M3.3). Sleep appears only as an average (D14): no per-day
 * sleep values and no sleep times.
 */
public record MemberHealthDto(Long memberId, LocalDate from, LocalDate to, FitnessGoal fitnessGoal, List<DayPoint> days,
                              ProgressDto.Averages averages, List<WorkoutDto> recentWorkouts, List<WeightDto> weights) {

    public record DayPoint(LocalDate date, boolean logged, Integer steps, Integer waterGlasses, int caloriesBurned,
                           int workoutMinutes) {}
}
