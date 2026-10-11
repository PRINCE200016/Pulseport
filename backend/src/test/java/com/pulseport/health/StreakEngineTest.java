package com.pulseport.health;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** M5.1: streak arithmetic and badge rules (spec glossary, 8.x StreakEngine, Appendix B). */
class StreakEngineTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 12);

    private static List<LocalDate> days(int... daysAgo) {
        List<LocalDate> dates = new ArrayList<>();
        for (int i = daysAgo.length - 1; i >= 0; i--) {
            dates.add(TODAY.minusDays(daysAgo[i]));
        }
        return dates.stream().sorted().toList();
    }

    private static List<LoggedDay> logged(List<LocalDate> dates, Integer steps, Integer sleep) {
        return dates.stream().map(d -> new LoggedDay(d, steps, sleep)).toList();
    }

    @Test
    @DisplayName("no logs: no streak")
    void empty() {
        assertThat(StreakEngine.streak(List.of(), TODAY)).isEqualTo(new StreakEngine.Streak(0, 0));
    }

    @Test
    @DisplayName("consecutive days ending today count, today included")
    void endingToday() {
        assertThat(StreakEngine.streak(days(0, 1, 2), TODAY)).isEqualTo(new StreakEngine.Streak(3, 3));
    }

    @Test
    @DisplayName("today not logged yet keeps the streak that ended yesterday")
    void todayNotLoggedYet() {
        assertThat(StreakEngine.streak(days(1, 2, 3, 4), TODAY)).isEqualTo(new StreakEngine.Streak(4, 4));
    }

    @Test
    @DisplayName("a missed yesterday breaks the current streak; the longest stays")
    void missedYesterday() {
        assertThat(StreakEngine.streak(days(2, 3, 4), TODAY)).isEqualTo(new StreakEngine.Streak(0, 3));
    }

    @Test
    @DisplayName("a gap starts a new run; the longest is the best run")
    void gaps() {
        assertThat(StreakEngine.streak(days(0, 1, 3, 4, 5, 6, 10), TODAY)).isEqualTo(new StreakEngine.Streak(2, 4));
    }

    @Test
    @DisplayName("back-filling a missed day inside the 7-day edit window joins the runs (D18)")
    void backfillRepairsStreak() {
        assertThat(StreakEngine.streak(days(0, 1, 3, 4, 5, 6), TODAY).current()).isEqualTo(2);
        assertThat(StreakEngine.streak(days(0, 1, 2, 3, 4, 5, 6), TODAY)).isEqualTo(new StreakEngine.Streak(7, 7));
    }

    @Test
    @DisplayName("days after today are ignored")
    void futureIgnored() {
        List<LocalDate> dates = new ArrayList<>(days(0, 1));
        dates.add(TODAY.plusDays(1));
        assertThat(StreakEngine.streak(dates, TODAY)).isEqualTo(new StreakEngine.Streak(2, 2));
    }

    @Test
    @DisplayName("shown streak: kept while the last log is today or yesterday, 0 after a whole missed day")
    void currentAsOf() {
        assertThat(StreakEngine.currentAsOf(5, TODAY, TODAY)).isEqualTo(5);
        assertThat(StreakEngine.currentAsOf(5, TODAY.minusDays(1), TODAY)).isEqualTo(5);
        assertThat(StreakEngine.currentAsOf(5, TODAY.minusDays(2), TODAY)).isZero();
        assertThat(StreakEngine.currentAsOf(0, null, TODAY)).isZero();
    }

    @Test
    @DisplayName("the day boundary is the gym's midnight, not UTC's")
    void gymTimezoneBoundary() {
        // 2026-10-11T19:00Z is already 00:30 on the 12th in Kolkata but still the 11th in UTC
        Instant instant = Instant.parse("2026-10-11T19:00:00Z");
        LocalDate kolkataToday = instant.atZone(ZoneId.of("Asia/Kolkata")).toLocalDate();
        LocalDate utcToday = instant.atZone(ZoneId.of("UTC")).toLocalDate();
        List<LocalDate> loggedUpTo10th = List.of(LocalDate.of(2026, 10, 9), LocalDate.of(2026, 10, 10));
        assertThat(StreakEngine.streak(loggedUpTo10th, utcToday).current()).isEqualTo(2);
        assertThat(StreakEngine.streak(loggedUpTo10th, kolkataToday).current()).isZero();
    }

    @Test
    @DisplayName("FIRST_LOG and streak badges at 3, 7 and 30 days")
    void streakBadges() {
        assertThat(StreakEngine.earned(List.of(), 0, 450, 0)).isEmpty();
        assertThat(StreakEngine.earned(logged(days(0), null, null), 0, 450, 1)).containsExactly(BadgeCode.FIRST_LOG);
        assertThat(StreakEngine.earned(logged(days(0, 1, 2), null, null), 0, 450, 3))
                .containsExactly(BadgeCode.FIRST_LOG, BadgeCode.STREAK_3);
        assertThat(StreakEngine.earned(logged(days(0), null, null), 0, 450, 30))
                .contains(BadgeCode.STREAK_3, BadgeCode.STREAK_7, BadgeCode.STREAK_30);
        assertThat(StreakEngine.earned(logged(days(0), null, null), 0, 450, 29)).doesNotContain(BadgeCode.STREAK_30);
    }

    @Test
    @DisplayName("STEPS_10K at 10,000 steps in one day")
    void steps() {
        assertThat(StreakEngine.earned(logged(days(0), 9_999, null), 0, 450, 1)).doesNotContain(BadgeCode.STEPS_10K);
        assertThat(StreakEngine.earned(logged(days(0), 10_000, null), 0, 450, 1)).contains(BadgeCode.STEPS_10K);
    }

    @Test
    @DisplayName("SLEEP_CHAMP_7 needs the sleep goal met on 7 consecutive days")
    void sleepChamp() {
        List<LocalDate> week = days(0, 1, 2, 3, 4, 5, 6);
        assertThat(StreakEngine.earned(logged(week, null, 450), 0, 450, 7)).contains(BadgeCode.SLEEP_CHAMP_7);
        assertThat(StreakEngine.earned(logged(week, null, 449), 0, 450, 7)).doesNotContain(BadgeCode.SLEEP_CHAMP_7);
        List<LoggedDay> oneShort = new ArrayList<>(logged(days(0, 1, 2, 4, 5, 6), null, 480));
        oneShort.add(3, new LoggedDay(TODAY.minusDays(3), 5000, null));
        assertThat(StreakEngine.earned(oneShort, 0, 450, 7)).doesNotContain(BadgeCode.SLEEP_CHAMP_7);
    }

    @Test
    @DisplayName("WORKOUT_20 at 20 workouts")
    void workouts() {
        assertThat(StreakEngine.earned(logged(days(0), null, null), 19, 450, 1)).doesNotContain(BadgeCode.WORKOUT_20);
        assertThat(StreakEngine.earned(logged(days(0), null, null), 20, 450, 1)).contains(BadgeCode.WORKOUT_20);
    }

    @Test
    @DisplayName("COMEBACK after 7 or more days without a log, never for the first log")
    void comeback() {
        assertThat(StreakEngine.earned(logged(days(0, 8), null, null), 0, 450, 1)).contains(BadgeCode.COMEBACK);
        assertThat(StreakEngine.earned(logged(days(0, 7), null, null), 0, 450, 1)).doesNotContain(BadgeCode.COMEBACK);
        assertThat(StreakEngine.earned(logged(days(0), null, null), 0, 450, 1)).doesNotContain(BadgeCode.COMEBACK);
    }
}
