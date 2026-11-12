package com.pulseport.health.dto;

import com.pulseport.health.BodyPart;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The post-workout quick log helpers (D91) and the body-part balance (D92). */
public final class WorkoutInsightDtos {

    private WorkoutInsightDtos() {}

    /** A catalogue exercise; secondaryPart may be null. */
    @Schema(name = "ExerciseDto")
    public record ExerciseDto(Long id, String name, String nameHi, BodyPart bodyPart, BodyPart secondaryPart) {}

    /**
     * What to prefill for a day's quick log. alreadyLogged: the id of a session logged that day, or
     * null. durationMinutes: from that day's first visit with punch-in and punch-out, rounded to 5,
     * else null. suggestedParts come from the plan day (suggestedFrom PLAN), else from the sessions
     * of the same weekday a week before (LAST_WEEK), else empty (suggestedFrom null).
     */
    @Schema(name = "WorkoutSuggestDto")
    public record SuggestDto(LocalDate date, Long alreadyLogged, Integer durationMinutes, List<BodyPart> suggestedParts,
                             String suggestedFrom, List<PlanExercise> planExercises, List<LastExercise> lastByExercise) {}

    /** An exercise of the day's plan; exerciseId is the matched catalogue exercise or null. reps as written in the plan. */
    @Schema(name = "WorkoutSuggestPlanExercise")
    public record PlanExercise(Long exerciseId, String name, Integer sets, String reps) {}

    /** The last logged sets, reps and weight of an exercise (any of them may be null). */
    @Schema(name = "WorkoutSuggestLastExercise")
    public record LastExercise(Long exerciseId, Integer sets, Integer reps, BigDecimal weightKg, LocalDate date) {}

    /**
     * One body part over the window: sessions and minutes of logged sessions that trained it, its last
     * day over the whole history (null when never) and days since then, and its share of all part
     * sessions in the window (percent).
     */
    @Schema(name = "WorkoutBalancePart")
    public record PartStat(BodyPart bodyPart, int sessions, int minutes, LocalDate lastDate, Integer daysSince, int sharePercent) {}

    /** reason: MISSED (not trained in the window), LEGS_BEHIND (legs well below the upper body) or LEAST_TRAINED. */
    @Schema(name = "WorkoutBalanceFocus")
    public record Focus(BodyPart bodyPart, String reason) {}

    /**
     * The body-part balance of the last {@code days} days ending today (D92), over the sessions the
     * member logged (synced phone workouts have no parts and are left out). minSessionsMet is false
     * below 3 sessions with parts; missed and focus are then null so the app does not nag.
     * suggestionKey is an i18n key: workoutBalance.logMore, workoutBalance.focus.missed,
     * workoutBalance.focus.legsBehind or workoutBalance.focus.leastTrained.
     */
    @Schema(name = "WorkoutBalanceDto")
    public record BalanceDto(int days, LocalDate from, LocalDate to, int sessions, int minutes, boolean minSessionsMet,
                             LocalDate lastLoggedDate, List<PartStat> parts, List<BodyPart> missed, Focus focus, String suggestionKey) {}
}
