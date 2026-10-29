package com.pulseport.health;

import com.pulseport.health.dto.GameDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** D87: XP per day, levels, week and today, streak and stats. */
class GameEngineTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 29); // a Thursday
    private static final GameEngine.Goals GOALS = new GameEngine.Goals(8000, 450, 8);

    private static GameDay day(LocalDate date, Integer steps, Integer sleep, Integer water, Integer mood) {
        return new GameDay(date, steps, sleep, water == null ? null : water.shortValue(), mood == null ? null : mood.shortValue());
    }

    @Test
    @DisplayName("level n starts at 50·n·(n−1) XP")
    void levels() {
        assertThat(GameEngine.levelStart(1)).isZero();
        assertThat(GameEngine.levelStart(2)).isEqualTo(100);
        assertThat(GameEngine.levelStart(3)).isEqualTo(300);
        assertThat(GameEngine.levelOf(0)).isEqualTo(1);
        assertThat(GameEngine.levelOf(99)).isEqualTo(1);
        assertThat(GameEngine.levelOf(100)).isEqualTo(2);
        assertThat(GameEngine.levelOf(299)).isEqualTo(2);
        assertThat(GameEngine.levelOf(300)).isEqualTo(3);
        for (int n = 1; n < 200; n++) {
            assertThat(GameEngine.levelOf(GameEngine.levelStart(n))).isEqualTo(n);
            assertThat(GameEngine.levelOf(GameEngine.levelStart(n + 1) - 1)).isEqualTo(n);
        }
    }

    @Test
    @DisplayName("every source adds its XP once per day; future days are ignored")
    void xpPerDay() {
        GameDto game = GameEngine.compute(TODAY,
                List.of(day(TODAY, 8000, 300, 8, 3), day(TODAY.minusDays(1), 7999, null, 7, null), day(TODAY.plusDays(1), 9000, 400, 9, 5)),
                List.of(TODAY, TODAY, TODAY.minusDays(3)), List.of(TODAY), List.of(TODAY.minusDays(1), TODAY.plusDays(1)), GOALS, 0);

        // today: visit 50 + workout 40 + steps 30 + water 20 + sleep 10 + mood 5 = 155; yesterday: weight 10; Monday: visit 50
        assertThat(game.todayXp()).isEqualTo(155);
        assertThat(game.xp()).isEqualTo(215);
        assertThat(game.weekXp()).isEqualTo(215);
        assertThat(game.level()).isEqualTo(2);
        assertThat(game.levelStartXp()).isEqualTo(100);
        assertThat(game.nextLevelXp()).isEqualTo(300);
        assertThat(game.streakDays()).isEqualTo(2);
    }

    @Test
    @DisplayName("the week starts on Monday; a day with a log but no XP does not count for the streak")
    void weekAndStreak() {
        LocalDate lastSunday = TODAY.minusDays(4);
        GameDto game = GameEngine.compute(TODAY, List.of(day(TODAY.minusDays(1), 100, null, null, null)),
                List.of(lastSunday, TODAY.minusDays(2)), List.of(), List.of(), GOALS, 0);
        assertThat(game.weekXp()).isEqualTo(50);
        assertThat(game.todayXp()).isZero();
        assertThat(game.streakDays()).isZero(); // yesterday had a log worth no XP

        assertThat(GameEngine.streak(Set.of(TODAY.minusDays(1), TODAY.minusDays(2)), TODAY)).isEqualTo(2);
        assertThat(GameEngine.streak(Set.of(TODAY, TODAY.minusDays(1), TODAY.minusDays(3)), TODAY)).isEqualTo(2);
        assertThat(GameEngine.streak(Set.of(TODAY.minusDays(2)), TODAY)).isZero();
    }

    @Test
    @DisplayName("stats over 30 days: averages of logged days against the goal, visit days × 5, capped at 100; 0 without data")
    void stats() {
        GameDto game = GameEngine.compute(TODAY,
                List.of(day(TODAY, 12000, 450, 10, null), day(TODAY.minusDays(1), 2000, 360, null, null),
                        day(TODAY.minusDays(30), 100000, 1, 0, null)),
                List.of(TODAY, TODAY.minusDays(29), TODAY.minusDays(30)), List.of(), List.of(), GOALS, 140);
        assertThat(game.stats().stamina()).isEqualTo(88);     // (12000 + 2000) / 2 = 7000 of 8000
        assertThat(game.stats().recovery()).isEqualTo(90);    // (450 + 360) / 2 = 405 of 450
        assertThat(game.stats().hydration()).isEqualTo(100);  // 10 of 8, capped
        assertThat(game.stats().consistency()).isEqualTo(10); // two visit days inside the 30
        assertThat(game.stats().strength()).isEqualTo(100);   // capped

        GameDto empty = GameEngine.compute(TODAY, List.of(), List.of(), List.of(), List.of(), new GameEngine.Goals(0, 0, 0), 0);
        assertThat(Arrays.asList(empty.stats().strength(), empty.stats().stamina(), empty.stats().consistency(),
                empty.stats().recovery(), empty.stats().hydration())).containsOnly(0);
        assertThat(empty.level()).isEqualTo(1);
        assertThat(empty.nextLevelXp()).isEqualTo(100);

        List<LocalDate> manyVisits = java.util.stream.IntStream.range(0, 25).mapToObj(TODAY::minusDays).toList();
        assertThat(GameEngine.compute(TODAY, List.of(), manyVisits, List.of(), List.of(), GOALS, 0).stats().consistency()).isEqualTo(100);
    }
}
