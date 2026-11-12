package com.pulseport.health;

import com.pulseport.health.dto.WorkoutInsightDtos.BalanceDto;
import com.pulseport.health.dto.WorkoutInsightDtos.PartStat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.pulseport.health.BodyPart.*;
import static org.assertj.core.api.Assertions.assertThat;

/** D92: the body-part balance rules. */
class WorkoutBalanceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 12);

    private static WorkoutBalance.Session s(int daysAgo, int minutes, BodyPart... parts) {
        return new WorkoutBalance.Session(TODAY.minusDays(daysAgo), minutes, Set.of(parts));
    }

    private static PartStat part(BalanceDto b, BodyPart p) {
        return b.parts().stream().filter(x -> x.bodyPart() == p).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("under 3 sessions with parts: stats only, no missed or focus; sessions without parts count only in totals")
    void tooFew() {
        BalanceDto b = WorkoutBalance.compute(TODAY, 7, List.of(s(1, 60, CHEST, ARMS), s(2, 30), s(3, 45, LEGS)),
                Map.of(CHEST, TODAY.minusDays(1)), TODAY.minusDays(1));

        assertThat(b.minSessionsMet()).isFalse();
        assertThat(b.missed()).isNull();
        assertThat(b.focus()).isNull();
        assertThat(b.suggestionKey()).isEqualTo("workoutBalance.logMore");
        assertThat(b.sessions()).isEqualTo(3);
        assertThat(b.minutes()).isEqualTo(135);
        assertThat(b.from()).isEqualTo(TODAY.minusDays(6));
        assertThat(b.parts()).extracting(PartStat::bodyPart).containsExactly(BodyPart.values());
        assertThat(part(b, CHEST).sessions()).isEqualTo(1);
        assertThat(part(b, CHEST).minutes()).isEqualTo(60);
        assertThat(part(b, CHEST).daysSince()).isEqualTo(1);
        assertThat(part(b, CHEST).sharePercent()).isEqualTo(33);
        assertThat(part(b, BACK).lastDate()).isNull();
        assertThat(part(b, BACK).daysSince()).isNull();
    }

    @Test
    @DisplayName("missed strength parts; focus is the one trained longest ago, never-trained first")
    void missed() {
        BalanceDto b = WorkoutBalance.compute(TODAY, 30, List.of(s(1, 60, CHEST, ARMS), s(3, 60, BACK), s(5, 40, LEGS, CARDIO)),
                Map.of(CHEST, TODAY.minusDays(1), ARMS, TODAY.minusDays(1), BACK, TODAY.minusDays(3), LEGS, TODAY.minusDays(5),
                        CARDIO, TODAY.minusDays(5), SHOULDERS, TODAY.minusDays(40)),
                TODAY.minusDays(1));

        assertThat(b.minSessionsMet()).isTrue();
        assertThat(b.missed()).containsExactly(SHOULDERS, CORE);
        assertThat(b.focus().bodyPart()).isEqualTo(CORE);
        assertThat(b.focus().reason()).isEqualTo("MISSED");
        assertThat(b.suggestionKey()).isEqualTo("workoutBalance.focus.missed");
    }

    @Test
    @DisplayName("nothing missed: legs behind the upper body, else the least trained part")
    void legsAndLeast() {
        List<WorkoutBalance.Session> upperHeavy = List.of(s(1, 60, CHEST, BACK, SHOULDERS, ARMS, CORE), s(2, 60, CHEST, BACK, ARMS),
                s(3, 60, LEGS, SHOULDERS));
        BalanceDto legs = WorkoutBalance.compute(TODAY, 30, upperHeavy, Map.of(), TODAY.minusDays(1));
        assertThat(legs.missed()).isEmpty();
        assertThat(legs.focus().bodyPart()).isEqualTo(LEGS);
        assertThat(legs.focus().reason()).isEqualTo("LEGS_BEHIND");
        assertThat(legs.suggestionKey()).isEqualTo("workoutBalance.focus.legsBehind");

        List<WorkoutBalance.Session> even = List.of(s(1, 60, CHEST, BACK, LEGS), s(2, 60, SHOULDERS, ARMS, LEGS), s(3, 60, CORE, CHEST, BACK));
        BalanceDto least = WorkoutBalance.compute(TODAY, 7, even,
                Map.of(SHOULDERS, TODAY.minusDays(2), ARMS, TODAY.minusDays(2), CORE, TODAY.minusDays(3)), TODAY.minusDays(1));
        assertThat(least.focus().bodyPart()).isEqualTo(CORE);
        assertThat(least.focus().reason()).isEqualTo("LEAST_TRAINED");
    }

    @Test
    @DisplayName("plan names match the catalogue by name or alias, any case, punctuation and a plural s")
    void keys() {
        assertThat(ExerciseCatalog.key("  Bench-Press!! ")).isEqualTo("bench press");
        assertThat(ExerciseCatalog.key("Push Ups")).isEqualTo("push ups");
    }
}
