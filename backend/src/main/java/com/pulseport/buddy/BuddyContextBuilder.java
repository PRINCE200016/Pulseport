package com.pulseport.buddy;

import com.pulseport.auth.User;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.health.StreakEngine;
import com.pulseport.health.WorkoutLog;
import com.pulseport.health.WorkoutLogRepository;
import com.pulseport.member.MemberProfile;
import com.pulseport.membership.MemberCoverage;
import com.pulseport.membership.MemberMembershipRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * The anonymised member context sent to the AI (spec 10.4, D35): goals, 7-day aggregates, streak,
 * today's log, membership days left, date and language of the caller only. It never contains the
 * name, phone, email, member code or anything about other members. Call inside a transaction.
 */
@Component
@RequiredArgsConstructor
public class BuddyContextBuilder {

    private final DailyHealthLogRepository dailyRepository;
    private final WorkoutLogRepository workoutRepository;
    private final MemberMembershipRepository membershipRepository;

    public String build(User member, MemberProfile profile, LocalDate today) {
        LocalDate from = today.minusDays(6);
        List<DailyHealthLog> logs = dailyRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAsc(member.getId(), from, today);
        List<WorkoutLog> workouts = workoutRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAscIdAsc(member.getId(), from, today);
        DailyHealthLog todayLog = logs.stream().filter(l -> today.equals(l.getLogDate())).findFirst().orElse(null);
        MemberCoverage coverage = MemberCoverage.of(membershipRepository.findByMemberIdOrderByStartDateDescIdDesc(member.getId()), today);
        int streak = StreakEngine.currentAsOf(profile.getCurrentStreak(), dailyRepository.findLastLogDate(member.getId()), today);
        boolean loggedToday = todayLog != null || workouts.stream().anyMatch(w -> today.equals(w.getLogDate()));

        return String.join("; ",
                "goal=" + (profile.getFitnessGoal() == null ? "not_set" : profile.getFitnessGoal().name()),
                "step_goal=" + profile.getStepGoal(),
                "sleep_goal=" + hours(profile.getSleepGoalMinutes()),
                "water_goal_glasses=" + profile.getWaterGoal(),
                "logged_days_7d=" + logs.size(),
                "avg_steps_7d=" + average(logs.stream().map(DailyHealthLog::getSteps).filter(Objects::nonNull).mapToDouble(Integer::doubleValue).average(), 0),
                "avg_sleep_7d=" + average(logs.stream().map(DailyHealthLog::getSleepMinutes).filter(Objects::nonNull).mapToDouble(m -> m / 60.0).average(), 1)
                        + (logs.stream().anyMatch(l -> l.getSleepMinutes() != null) ? "h" : ""),
                "avg_water_7d=" + average(logs.stream().map(DailyHealthLog::getWaterGlasses).filter(Objects::nonNull).mapToDouble(Short::doubleValue).average(), 1),
                "workouts_7d=" + workouts.size(),
                "workout_minutes_7d=" + workouts.stream().mapToInt(w -> w.getDurationMinutes()).sum(),
                "streak=" + streak,
                "today_logged=" + loggedToday,
                "today_steps=" + (todayLog == null || todayLog.getSteps() == null ? "none" : todayLog.getSteps()),
                "today_sleep=" + (todayLog == null || todayLog.getSleepMinutes() == null ? "none" : hours(todayLog.getSleepMinutes())),
                "today_water_glasses=" + (todayLog == null || todayLog.getWaterGlasses() == null ? "none" : todayLog.getWaterGlasses()),
                "membership_days_left=" + (coverage.current() == null ? "none" : ChronoUnit.DAYS.between(today, coverage.paidUntil())),
                "date=" + today,
                "weekday=" + today.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH),
                "language=" + profile.getBuddyLanguage());
    }

    private static String hours(Integer minutes) {
        return minutes == null ? "none" : String.format(Locale.ROOT, "%.1fh", minutes / 60.0);
    }

    private static String average(OptionalDouble value, int decimals) {
        return value.isEmpty() ? "none" : String.format(Locale.ROOT, "%." + decimals + "f", value.getAsDouble());
    }
}
