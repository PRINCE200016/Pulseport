package com.pulseport.buddy;

import java.util.List;
import java.util.stream.Stream;

/**
 * Template categories (spec 7.7) and the condition keys each understands. ANY always matches and is
 * the last resort; the others are tried first when the member's data fits them.
 */
public enum BuddyTemplateCategory {
    LOG_REACTION(List.of("STEPS_GTE_10000", "SLEEP_LT_360", "WORKOUT_LOGGED")),
    MORNING(List.of("YESTERDAY_STEPS_GOAL_MET", "YESTERDAY_SLEEP_LT_360", "YESTERDAY_NOT_LOGGED")),
    COMEBACK(List.of()),
    STREAK(List.of("STREAK_GTE_7")),
    GOAL_HIT(List.of("STEPS_GOAL", "SLEEP_GOAL", "WATER_GOAL")),
    LIMIT_REACHED(List.of()),
    AI_UNAVAILABLE(List.of()),
    WEEKLY_RECAP(List.of("NO_LOGS"));

    public static final String ANY = "ANY";

    private final List<String> conditionKeys;

    BuddyTemplateCategory(List<String> conditionKeys) {
        this.conditionKeys = conditionKeys;
    }

    /** Condition keys a template of this category may use, ANY included. */
    public List<String> allowedConditions() {
        return Stream.concat(conditionKeys.stream(), Stream.of(ANY)).toList();
    }
}
