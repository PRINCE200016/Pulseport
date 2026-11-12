package com.pulseport.health;

import com.pulseport.health.dto.GameDto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * XP, level, streak and stats of the member game (D87), derived from existing data only. No database
 * access. Per day: a visit +50, the plan workout ticked done or a workout logged +40 (once a day; D78,
 * D91), steps goal hit +30, water goal hit +20, sleep logged +10, weight logged +10, mood logged +5.
 * Goals are the member's current goals.
 */
public final class GameEngine {

    static final int VISIT_XP = 50;
    static final int WORKOUT_DONE_XP = 40;
    static final int STEPS_GOAL_XP = 30;
    static final int WATER_GOAL_XP = 20;
    static final int SLEEP_LOGGED_XP = 10;
    static final int WEIGHT_LOGGED_XP = 10;
    static final int MOOD_LOGGED_XP = 5;

    /** Stats look at the last 30 days, today included. */
    public static final int STATS_DAYS = 30;
    /** Consistency: 20 visit days in 30 days is 100 (5 points a visit day). */
    static final int CONSISTENCY_PER_VISIT_DAY = 5;

    private GameEngine() {}

    /** The member's current goals (profile values, defaults 8000 steps, 450 sleep minutes, 8 glasses). */
    public record Goals(int steps, int sleepMinutes, int waterGlasses) {}

    /**
     * @param days          logged days (any order); days after today are ignored
     * @param visitDays     days with a visit, in the gym timezone
     * @param workoutDays   days the plan workout was ticked done or a workout was logged (repeats count once)
     * @param weightDays    days a weight was logged
     * @param strength      the strength stat (from the plan completion), already 0-100
     */
    public static GameDto compute(LocalDate today, Collection<GameDay> days, Collection<LocalDate> visitDays,
                                  Collection<LocalDate> workoutDays, Collection<LocalDate> weightDays, Goals goals, int strength) {
        Map<LocalDate, Integer> xpByDay = new HashMap<>();
        new HashSet<>(visitDays).forEach(d -> add(xpByDay, today, d, VISIT_XP));
        new HashSet<>(workoutDays).forEach(d -> add(xpByDay, today, d, WORKOUT_DONE_XP));
        new HashSet<>(weightDays).forEach(d -> add(xpByDay, today, d, WEIGHT_LOGGED_XP));
        for (GameDay day : days) {
            int xp = (reached(day.steps(), goals.steps()) ? STEPS_GOAL_XP : 0)
                    + (reached(day.waterGlasses() == null ? null : day.waterGlasses().intValue(), goals.waterGlasses()) ? WATER_GOAL_XP : 0)
                    + (day.sleepMinutes() != null ? SLEEP_LOGGED_XP : 0)
                    + (day.mood() != null ? MOOD_LOGGED_XP : 0);
            add(xpByDay, today, day.date(), xp);
        }

        int total = xpByDay.values().stream().mapToInt(Integer::intValue).sum();
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        int week = xpByDay.entrySet().stream().filter(e -> !e.getKey().isBefore(monday)).mapToInt(Map.Entry::getValue).sum();
        int level = levelOf(total);

        LocalDate from = today.minusDays(STATS_DAYS - 1L);
        List<GameDay> recent = days.stream().filter(d -> !d.date().isBefore(from) && !d.date().isAfter(today)).toList();
        long recentVisitDays = new HashSet<>(visitDays).stream().filter(d -> !d.isBefore(from) && !d.isAfter(today)).count();
        GameDto.Stats stats = new GameDto.Stats(
                clamp(strength),
                percentOfGoal(recent.stream().map(GameDay::steps).toList(), goals.steps()),
                clamp((int) recentVisitDays * CONSISTENCY_PER_VISIT_DAY),
                percentOfGoal(recent.stream().map(GameDay::sleepMinutes).toList(), goals.sleepMinutes()),
                percentOfGoal(recent.stream().map(d -> d.waterGlasses() == null ? null : d.waterGlasses().intValue()).toList(),
                        goals.waterGlasses()));
        return new GameDto(level, total, levelStart(level), levelStart(level + 1), week, xpByDay.getOrDefault(today, 0),
                streak(xpByDay.keySet(), today), stats);
    }

    /** Level n starts at 50·n·(n−1) XP: level 1 at 0, level 2 at 100, level 3 at 300. */
    static int levelStart(int level) {
        return 50 * level * (level - 1);
    }

    static int levelOf(int xp) {
        int level = Math.max(1, (int) ((1 + Math.sqrt(1 + xp * 0.08)) / 2));
        while (levelStart(level + 1) <= xp) level++;
        while (level > 1 && levelStart(level) > xp) level--;
        return level;
    }

    /** Consecutive days with XP ending today, or yesterday while today has none yet. */
    static int streak(Set<LocalDate> xpDays, LocalDate today) {
        LocalDate day = xpDays.contains(today) ? today : today.minusDays(1);
        int streak = 0;
        while (xpDays.contains(day)) {
            streak++;
            day = day.minusDays(1);
        }
        return streak;
    }

    /** Average of the logged values (nulls skipped) as a percentage of the goal, capped at 100; 0 without data or goal. */
    static int percentOfGoal(List<Integer> values, int goal) {
        List<Integer> logged = values.stream().filter(v -> v != null).toList();
        if (logged.isEmpty() || goal <= 0) return 0;
        double average = logged.stream().mapToInt(Integer::intValue).average().orElse(0);
        return clamp((int) Math.round(average * 100 / goal));
    }

    private static void add(Map<LocalDate, Integer> xpByDay, LocalDate today, LocalDate day, int xp) {
        if (xp > 0 && !day.isAfter(today)) xpByDay.merge(day, xp, Integer::sum);
    }

    private static boolean reached(Integer value, int goal) {
        return value != null && goal > 0 && value >= goal;
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }
}
