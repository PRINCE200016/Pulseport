package com.pulseport.buddy;

import java.util.EnumSet;
import java.util.Set;

/**
 * The condition_key of a template (spec 7.x): the day data a template fits. ANY always fits;
 * a matching specific condition is preferred over ANY.
 */
public enum BuddyCondition {
    ANY,
    STEPS_GTE_10000,
    STEPS_LT_3000,
    SLEEP_LT_360,
    SLEEP_GTE_420,
    WATER_GTE_8,
    WORKOUT_DONE;

    /** The conditions one day's data meets (ANY included); null values meet nothing. */
    public static Set<BuddyCondition> of(Integer steps, Integer sleepMinutes, Integer waterGlasses, int workouts) {
        Set<BuddyCondition> set = EnumSet.of(ANY);
        if (steps != null && steps >= 10_000) {
            set.add(STEPS_GTE_10000);
        }
        if (steps != null && steps < 3_000) {
            set.add(STEPS_LT_3000);
        }
        if (sleepMinutes != null && sleepMinutes < 360) {
            set.add(SLEEP_LT_360);
        }
        if (sleepMinutes != null && sleepMinutes >= 420) {
            set.add(SLEEP_GTE_420);
        }
        if (waterGlasses != null && waterGlasses >= 8) {
            set.add(WATER_GTE_8);
        }
        if (workouts > 0) {
            set.add(WORKOUT_DONE);
        }
        return set;
    }
}
