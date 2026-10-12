package com.pulseport.health;

import com.pulseport.health.dto.ProgressDto;
import com.pulseport.health.dto.WeightDto;
import com.pulseport.member.MemberProfile;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

/** Builds day-by-day series, averages and goal counts from logged rows. No database access. */
public final class HealthSeries {

    private HealthSeries() {}

    public static ProgressDto progress(String range, LocalDate from, LocalDate to, List<DailyHealthLog> logs, List<WorkoutLog> workouts,
                                List<WeightLog> weights, MemberProfile profile) {
        List<ProgressDto.DayPoint> days = days(from, to, logs, workouts);
        List<ProgressDto.DayPoint> logged = days.stream().filter(ProgressDto.DayPoint::logged).toList();
        ProgressDto.GoalDays goalDays = new ProgressDto.GoalDays(
                (int) logged.stream().filter(d -> d.steps() != null && d.steps() >= profile.getStepGoal()).count(),
                (int) logged.stream().filter(d -> d.sleepMinutes() != null && d.sleepMinutes() >= profile.getSleepGoalMinutes()).count(),
                (int) logged.stream().filter(d -> d.waterGlasses() != null && d.waterGlasses() >= profile.getWaterGoal()).count());
        return new ProgressDto(range, from, to, days, averages(logged), goalDays,
                weights.stream().map(w -> new WeightDto(w.getLogDate(), w.getWeightKg())).toList());
    }

    /** One point per calendar day from {@code from} to {@code to}; logged when a day row or a workout exists. */
    static List<ProgressDto.DayPoint> days(LocalDate from, LocalDate to, List<DailyHealthLog> logs, List<WorkoutLog> workouts) {
        Map<LocalDate, DailyHealthLog> byDate = new HashMap<>();
        logs.forEach(l -> byDate.put(l.getLogDate(), l));
        Map<LocalDate, List<WorkoutLog>> workoutsByDate = workouts.stream().collect(Collectors.groupingBy(WorkoutLog::getLogDate));
        List<ProgressDto.DayPoint> days = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            DailyHealthLog log = byDate.get(d);
            List<WorkoutLog> dayWorkouts = workoutsByDate.getOrDefault(d, List.of());
            int workoutMinutes = dayWorkouts.stream().mapToInt(WorkoutLog::getDurationMinutes).sum();
            int workoutCalories = dayWorkouts.stream().mapToInt(WorkoutLog::getCaloriesBurned).sum();
            days.add(new ProgressDto.DayPoint(d, log != null || !dayWorkouts.isEmpty(),
                    log == null ? null : log.getSteps(), log == null ? null : log.getSleepMinutes(),
                    log == null || log.getWaterGlasses() == null ? null : log.getWaterGlasses().intValue(),
                    log == null ? workoutCalories : log.getTotalCaloriesBurned(), workoutMinutes));
        }
        return days;
    }

    /** Averages over logged days; a value missing on a day does not count towards its average. */
    static ProgressDto.Averages averages(List<ProgressDto.DayPoint> logged) {
        return new ProgressDto.Averages(logged.size(),
                average(logged, ProgressDto.DayPoint::steps), average(logged, ProgressDto.DayPoint::sleepMinutes),
                average(logged, ProgressDto.DayPoint::waterGlasses),
                averageInt(logged, ProgressDto.DayPoint::caloriesBurned), averageInt(logged, ProgressDto.DayPoint::workoutMinutes));
    }

    private static Integer average(List<ProgressDto.DayPoint> days, java.util.function.Function<ProgressDto.DayPoint, Integer> value) {
        OptionalDouble avg = days.stream().map(value).filter(java.util.Objects::nonNull).mapToInt(Integer::intValue).average();
        return avg.isPresent() ? (int) Math.round(avg.getAsDouble()) : null;
    }

    private static Integer averageInt(List<ProgressDto.DayPoint> days, ToIntFunction<ProgressDto.DayPoint> value) {
        OptionalDouble avg = days.stream().mapToInt(value).average();
        return avg.isPresent() ? (int) Math.round(avg.getAsDouble()) : null;
    }
}
