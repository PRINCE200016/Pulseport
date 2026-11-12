package com.pulseport.memberreport;

import com.pulseport.attendance.AttendanceRepository;
import com.pulseport.auth.User;
import com.pulseport.health.BodyPart;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.health.LogSource;
import com.pulseport.health.MemberGameService;
import com.pulseport.health.WeightLog;
import com.pulseport.health.WeightLogRepository;
import com.pulseport.health.WorkoutLog;
import com.pulseport.health.WorkoutLogRepository;
import com.pulseport.health.dto.GameDto;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.MemberProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * The numbers of a member's report for one period (D97), from existing data only: visits (and the
 * period before), daily logs against the member's goals, weights, workouts with effort and body parts
 * (synced phone workouts count as sessions but have no parts) and the XP and level change (D87).
 */
@Component
@RequiredArgsConstructor
class ReportStatsBuilder {

    /** How far back the start weight may come from when none was logged in the period. */
    static final int WEIGHT_LOOKBACK_DAYS = 30;

    private final CurrentMember currentMember;
    private final AttendanceRepository attendanceRepository;
    private final DailyHealthLogRepository dailyRepository;
    private final WeightLogRepository weightRepository;
    private final WorkoutLogRepository workoutRepository;
    private final MemberGameService gameService;

    ReportStats build(User member, ReportPeriod period, LocalDate start, LocalDate end) {
        ZoneId zone = currentMember.zone(member);
        MemberProfile profile = currentMember.profileOrDefault(member);
        int days = (int) ChronoUnit.DAYS.between(start, end) + 1;

        Set<LocalDate> visits = visitDays(member, zone, start, end);
        LocalDate prevStart = period.before(start);
        int previousVisits = visitDays(member, zone, prevStart, start.minusDays(1)).size();

        List<DailyHealthLog> logs = dailyRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAsc(member.getId(), start, end);
        int stepGoal = Objects.requireNonNullElse(profile.getStepGoal(), 8000);
        int sleepGoal = Objects.requireNonNullElse(profile.getSleepGoalMinutes(), 450);
        int waterGoal = Objects.requireNonNullElse(profile.getWaterGoal(), 8);
        List<Integer> steps = logs.stream().map(DailyHealthLog::getSteps).filter(Objects::nonNull).toList();
        List<Integer> sleep = logs.stream().map(DailyHealthLog::getSleepMinutes).filter(Objects::nonNull).toList();
        List<Integer> water = logs.stream().map(DailyHealthLog::getWaterGlasses).filter(Objects::nonNull).map(Short::intValue).toList();
        List<Integer> mood = logs.stream().map(DailyHealthLog::getMood).filter(Objects::nonNull).map(Short::intValue).toList();

        List<WorkoutLog> workouts = workoutRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAscIdAsc(member.getId(), start, end);
        Map<BodyPart, Integer> parts = new EnumMap<>(BodyPart.class);
        workouts.stream().filter(w -> w.getSource() != LogSource.MOBILE_APP)
                .forEach(w -> w.getBodyParts().forEach(p -> parts.merge(p, 1, Integer::sum)));
        List<Integer> efforts = workouts.stream().map(WorkoutLog::getEffort).filter(Objects::nonNull).map(Short::intValue).toList();
        Set<LocalDate> active = new TreeSet<>(visits);
        workouts.forEach(w -> active.add(w.getLogDate()));

        GameDto before = gameService.compute(member, start.minusDays(1));
        GameDto after = gameService.compute(member, end);

        return new ReportStats(days, visits.size(), previousVisits, longestRun(visits), days - active.size(),
                new ReportStats.Steps(avgInt(steps), stepGoal, (int) steps.stream().filter(s -> s >= stepGoal).count(), steps.size()),
                new ReportStats.Sleep(avgInt(sleep), sleepGoal, sleep.size()),
                new ReportStats.Water(avg(water, 1), waterGoal, water.size()),
                weight(member, start, end),
                new ReportStats.Mood(avg(mood, 1), mood.size()),
                new ReportStats.Workouts(workouts.size(), workouts.stream().mapToInt(WorkoutLog::getDurationMinutes).sum(), avg(efforts, 1),
                        parts.entrySet().stream().map(e -> new ReportStats.PartCount(e.getKey(), e.getValue())).toList(),
                        BodyPart.STRENGTH.stream().filter(p -> !parts.containsKey(p)).sorted().toList()),
                new ReportStats.Xp(Math.max(0, after.xp() - before.xp()), before.level(), after.level()));
    }

    private Set<LocalDate> visitDays(User member, ZoneId zone, LocalDate from, LocalDate to) {
        Set<LocalDate> days = new TreeSet<>();
        attendanceRepository.findByMemberIdAndCheckInAtGreaterThanEqualAndCheckInAtLessThanOrderByCheckInAtAsc(member.getId(),
                        from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant())
                .forEach(a -> days.add(a.getCheckInAt().atZone(zone).toLocalDate()));
        return days;
    }

    /** Start: the last weight up to the period's first day (looking back 30 days), else the first in it; end: the last in it. */
    private ReportStats.Weight weight(User member, LocalDate start, LocalDate end) {
        List<WeightLog> weights = weightRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAsc(member.getId(),
                start.minusDays(WEIGHT_LOOKBACK_DAYS), end);
        List<WeightLog> inPeriod = weights.stream().filter(w -> !w.getLogDate().isBefore(start)).toList();
        if (inPeriod.isEmpty()) return new ReportStats.Weight(null, null, null);
        WeightLog first = weights.stream().filter(w -> !w.getLogDate().isAfter(start)).reduce((a, b) -> b).orElse(inPeriod.get(0));
        BigDecimal from = first.getWeightKg();
        BigDecimal to = inPeriod.get(inPeriod.size() - 1).getWeightKg();
        return new ReportStats.Weight(from, to, to.subtract(from));
    }

    static int longestRun(Set<LocalDate> days) {
        int best = 0;
        int run = 0;
        LocalDate previous = null;
        for (LocalDate d : new TreeSet<>(days)) {
            run = previous != null && previous.plusDays(1).equals(d) ? run + 1 : 1;
            best = Math.max(best, run);
            previous = d;
        }
        return best;
    }

    private static Integer avgInt(List<Integer> values) {
        return values.isEmpty() ? null : (int) Math.round(values.stream().mapToInt(Integer::intValue).average().orElse(0));
    }

    private static BigDecimal avg(List<Integer> values, int scale) {
        if (values.isEmpty()) return null;
        return BigDecimal.valueOf(values.stream().mapToInt(Integer::intValue).sum())
                .divide(BigDecimal.valueOf(values.size()), scale, RoundingMode.HALF_UP);
    }
}
