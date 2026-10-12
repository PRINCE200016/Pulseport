package com.pulseport.buddy;

import com.pulseport.member.BuddyLanguage;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The template selection engine (M5.2, spec 10.2): which category and condition fit the member's
 * data, and which active template to show. Pure functions, no database and no AI.
 *
 * <p>Home message priority: COMEBACK (no log for 2+ days) &gt; GOAL_HIT (a goal met today) &gt;
 * STREAK (3+ days) &gt; MORNING (from yesterday's data). A log reaction for today: GOAL_HIT &gt;
 * STREAK &gt; LOG_REACTION; for an earlier day only LOG_REACTION.</p>
 */
public final class BuddyTemplates {

    /** Placeholders a template may use; anything else is rejected when a template is saved. */
    public static final Set<String> PLACEHOLDERS = Set.of("buddy", "name", "steps", "sleep", "water", "streak", "days",
            "workouts", "minutes");

    static final int STREAK_MIN = 3;
    static final int STREAK_LONG = 7;
    static final int STEPS_BIG_DAY = 10_000;
    static final int SHORT_SLEEP_MINUTES = 360;

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z]+)}");

    private BuddyTemplates() {}

    /**
     * The member's data a template is chosen from. The "day" fields are today's values for the Home
     * message, or the saved day's values for a log reaction.
     */
    public record Facts(LocalDate today, boolean dayLogged, Integer daySteps, Integer daySleepMinutes, Integer dayWater,
                        int stepGoal, int sleepGoalMinutes, int waterGoal, int streak, LocalDate lastLogged,
                        boolean yesterdayLogged, Integer yesterdaySteps, Integer yesterdaySleepMinutes) {}

    /** A category, its condition keys in priority order (ANY is tried after them) and the placeholder values. */
    public record Choice(BuddyTemplateCategory category, List<String> conditions, Map<String, String> values) {}

    public static Choice forHome(Facts f) {
        if (f.lastLogged() != null && !f.dayLogged() && f.lastLogged().isBefore(f.today().minusDays(2))) {
            return new Choice(BuddyTemplateCategory.COMEBACK, List.of(), Map.of());
        }
        List<String> hits = goalsHit(f);
        if (f.dayLogged() && !hits.isEmpty()) {
            return new Choice(BuddyTemplateCategory.GOAL_HIT, hits, dayValues(f, null));
        }
        if (f.streak() >= STREAK_MIN) {
            return streak(f);
        }
        if (f.lastLogged() == null) {
            return new Choice(BuddyTemplateCategory.MORNING, List.of(), Map.of());
        }
        List<String> conditions = new ArrayList<>();
        Map<String, String> values = new HashMap<>();
        if (!f.yesterdayLogged()) {
            conditions.add("YESTERDAY_NOT_LOGGED");
        } else {
            if (f.yesterdaySteps() != null && f.yesterdaySteps() >= f.stepGoal()) {
                conditions.add("YESTERDAY_STEPS_GOAL_MET");
            }
            if (f.yesterdaySleepMinutes() != null && f.yesterdaySleepMinutes() < SHORT_SLEEP_MINUTES) {
                conditions.add("YESTERDAY_SLEEP_LT_360");
            }
            put(values, "steps", steps(f.yesterdaySteps()));
            put(values, "sleep", hours(f.yesterdaySleepMinutes()));
        }
        return new Choice(BuddyTemplateCategory.MORNING, conditions, values);
    }

    /** @param workoutMinutes minutes of the workout just saved, or null for a daily log save */
    public static Choice forLogReaction(Facts f, boolean savedToday, Integer workoutMinutes) {
        if (savedToday) {
            List<String> hits = goalsHit(f);
            if (!hits.isEmpty()) {
                return new Choice(BuddyTemplateCategory.GOAL_HIT, hits, dayValues(f, workoutMinutes));
            }
            if (f.streak() >= STREAK_MIN) {
                return streak(f);
            }
        }
        List<String> conditions = new ArrayList<>();
        if (workoutMinutes != null) {
            conditions.add("WORKOUT_LOGGED");
        } else {
            if (f.daySteps() != null && f.daySteps() >= STEPS_BIG_DAY) {
                conditions.add("STEPS_GTE_10000");
            }
            if (f.daySleepMinutes() != null && f.daySleepMinutes() < SHORT_SLEEP_MINUTES) {
                conditions.add("SLEEP_LT_360");
            }
        }
        return new Choice(BuddyTemplateCategory.LOG_REACTION, conditions, dayValues(f, workoutMinutes));
    }

    /**
     * The first condition (then ANY) with an active template in the member's language (English as
     * fallback) whose placeholders all have values; seed picks among equal candidates.
     */
    public static Optional<String> pick(List<BuddyMessageTemplate> active, Choice choice, BuddyLanguage language,
                                        Map<String, String> common, long seed) {
        Map<String, String> values = new HashMap<>(common);
        values.putAll(choice.values());
        Set<BuddyLanguage> languages = new LinkedHashSet<>(List.of(language, BuddyLanguage.ENGLISH));
        List<String> conditions = new ArrayList<>(choice.conditions());
        conditions.add(BuddyTemplateCategory.ANY);
        for (BuddyLanguage lang : languages) {
            for (String condition : conditions) {
                List<BuddyMessageTemplate> candidates = active.stream()
                        .filter(t -> Boolean.TRUE.equals(t.getActive()) && t.getCategory() == choice.category()
                                && t.getLanguage() == lang && condition.equals(t.getConditionKey())
                                && values.keySet().containsAll(placeholders(t.getMessageText())))
                        .toList();
                if (!candidates.isEmpty()) {
                    return Optional.of(render(candidates.get(Math.floorMod(seed, candidates.size())).getMessageText(), values));
                }
            }
        }
        return Optional.empty();
    }

    public static Set<String> placeholders(String text) {
        Set<String> names = new LinkedHashSet<>();
        Matcher m = PLACEHOLDER.matcher(text);
        while (m.find()) {
            names.add(m.group(1));
        }
        return names;
    }

    static String render(String text, Map<String, String> values) {
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(out, Matcher.quoteReplacement(values.getOrDefault(m.group(1), m.group())));
        }
        m.appendTail(out);
        return out.toString();
    }

    static List<String> goalsHit(Facts f) {
        List<String> hits = new ArrayList<>();
        if (f.daySteps() != null && f.daySteps() >= f.stepGoal()) {
            hits.add("STEPS_GOAL");
        }
        if (f.daySleepMinutes() != null && f.daySleepMinutes() >= f.sleepGoalMinutes()) {
            hits.add("SLEEP_GOAL");
        }
        if (f.dayWater() != null && f.dayWater() >= f.waterGoal()) {
            hits.add("WATER_GOAL");
        }
        return hits;
    }

    /** "9,200" (Latin digits in every Buddy language, like the rest of the app's numbers). */
    public static String steps(Integer steps) {
        return steps == null ? null : String.format(Locale.ENGLISH, "%,d", steps);
    }

    /** Minutes as hours with at most one decimal: 420 is "7", 390 is "6.5". */
    public static String hours(Integer minutes) {
        if (minutes == null) {
            return null;
        }
        double h = Math.round(minutes / 6.0) / 10.0;
        return h == Math.rint(h) ? String.valueOf((long) h) : String.valueOf(h);
    }

    private static Choice streak(Facts f) {
        return new Choice(BuddyTemplateCategory.STREAK, f.streak() >= STREAK_LONG ? List.of("STREAK_GTE_7") : List.of(),
                Map.of("streak", String.valueOf(f.streak())));
    }

    private static Map<String, String> dayValues(Facts f, Integer workoutMinutes) {
        Map<String, String> values = new HashMap<>();
        put(values, "steps", steps(f.daySteps()));
        put(values, "sleep", hours(f.daySleepMinutes()));
        put(values, "water", f.dayWater() == null ? null : String.valueOf(f.dayWater()));
        put(values, "minutes", workoutMinutes == null ? null : String.valueOf(workoutMinutes));
        put(values, "streak", String.valueOf(f.streak()));
        return values;
    }

    private static void put(Map<String, String> values, String key, String value) {
        if (value != null) {
            values.put(key, value);
        }
    }
}
