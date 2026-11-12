package com.pulseport.health;

import com.pulseport.health.dto.WorkoutInsightDtos.BalanceDto;
import com.pulseport.health.dto.WorkoutInsightDtos.Focus;
import com.pulseport.health.dto.WorkoutInsightDtos.PartStat;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The body-part balance (D92), pure arithmetic over logged sessions. A part's sessions and minutes
 * count the window's sessions that trained it. With at least {@link #MIN_SESSIONS} sessions with
 * parts: missed are the strength parts not trained in the window; the focus is the missed part
 * trained longest ago (never first), else legs when they had under a quarter of the upper-body part
 * sessions, else the strength part with the fewest sessions (then the oldest last day).
 */
public final class WorkoutBalance {

    public static final int MIN_SESSIONS = 3;

    private WorkoutBalance() {}

    /** A logged session in the window. */
    public record Session(LocalDate date, int minutes, Set<BodyPart> parts) {}

    public static BalanceDto compute(LocalDate today, int days, Collection<Session> sessions, Map<BodyPart, LocalDate> lastDates,
                                     LocalDate lastLoggedDate) {
        LocalDate from = today.minusDays(days - 1L);
        Map<BodyPart, int[]> stats = new EnumMap<>(BodyPart.class);
        for (BodyPart p : BodyPart.values()) stats.put(p, new int[2]);
        int minutes = 0;
        int withParts = 0;
        int partSessions = 0;
        for (Session s : sessions) {
            minutes += s.minutes();
            if (s.parts().isEmpty()) continue;
            withParts++;
            for (BodyPart p : s.parts()) {
                stats.get(p)[0]++;
                stats.get(p)[1] += s.minutes();
                partSessions++;
            }
        }
        List<PartStat> parts = new ArrayList<>();
        for (BodyPart p : BodyPart.values()) {
            int[] st = stats.get(p);
            LocalDate last = lastDates.get(p);
            parts.add(new PartStat(p, st[0], st[1], last, last == null ? null : (int) ChronoUnit.DAYS.between(last, today),
                    partSessions == 0 ? 0 : (int) Math.round(st[0] * 100.0 / partSessions)));
        }

        boolean enough = withParts >= MIN_SESSIONS;
        if (!enough) {
            return new BalanceDto(days, from, today, sessions.size(), minutes, false, lastLoggedDate, parts, null, null,
                    "workoutBalance.logMore");
        }
        Comparator<BodyPart> oldestFirst = Comparator.comparing((BodyPart p) -> lastDates.get(p),
                Comparator.nullsFirst(Comparator.naturalOrder())).thenComparing(Comparator.naturalOrder());
        List<BodyPart> missed = BodyPart.STRENGTH.stream().filter(p -> stats.get(p)[0] == 0).sorted().toList();
        Focus focus;
        if (!missed.isEmpty()) {
            focus = new Focus(missed.stream().min(oldestFirst).orElseThrow(), "MISSED");
        } else {
            int upper = BodyPart.UPPER.stream().mapToInt(p -> stats.get(p)[0]).sum();
            if (stats.get(BodyPart.LEGS)[0] * 4 < upper) {
                focus = new Focus(BodyPart.LEGS, "LEGS_BEHIND");
            } else {
                BodyPart least = BodyPart.STRENGTH.stream()
                        .min(Comparator.comparingInt((BodyPart p) -> stats.get(p)[0]).thenComparing(oldestFirst)).orElseThrow();
                focus = new Focus(least, "LEAST_TRAINED");
            }
        }
        String key = switch (focus.reason()) {
            case "MISSED" -> "workoutBalance.focus.missed";
            case "LEGS_BEHIND" -> "workoutBalance.focus.legsBehind";
            default -> "workoutBalance.focus.leastTrained";
        };
        return new BalanceDto(days, from, today, sessions.size(), minutes, true, lastLoggedDate, parts, missed, focus, key);
    }
}
