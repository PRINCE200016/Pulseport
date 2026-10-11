package com.pulseport.health;

/** Badge codes and how each is earned (spec Appendix B). Declaration order is the display order. */
public enum BadgeCode {
    FIRST_LOG("First log", "Log your first day."),
    STREAK_3("3-day streak", "Log 3 days in a row."),
    STREAK_7("7-day streak", "Log 7 days in a row."),
    STREAK_30("30-day streak", "Log 30 days in a row."),
    STEPS_10K("10K steps", "Walk 10,000 steps in a day."),
    SLEEP_CHAMP_7("Sleep champ", "Meet your sleep goal 7 days in a row."),
    WORKOUT_20("20 workouts", "Log 20 workouts."),
    COMEBACK("Comeback", "Log again after 7 or more days without a log.");

    private final String title;
    private final String howToEarn;

    BadgeCode(String title, String howToEarn) {
        this.title = title;
        this.howToEarn = howToEarn;
    }

    public String title() {
        return title;
    }

    public String howToEarn() {
        return howToEarn;
    }
}
