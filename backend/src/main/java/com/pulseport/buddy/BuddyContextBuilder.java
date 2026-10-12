package com.pulseport.buddy;

import com.pulseport.auth.User;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.health.HealthSeries;
import com.pulseport.health.StreakEngine;
import com.pulseport.health.WorkoutLogRepository;
import com.pulseport.health.dto.ProgressDto;
import com.pulseport.health.dto.WeeklySummaryDto;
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
import java.util.StringJoiner;

/**
 * The compact, anonymised member context sent to the AI (spec 10.4, BR-17, D35): only the caller's
 * own goals, 7-day averages, streak, today's log and membership days left. Never a name, phone,
 * email, member code, gym or branch; no calendar dates (only the weekday).
 */
@Component
@RequiredArgsConstructor
public class BuddyContextBuilder {

    private final DailyHealthLogRepository dailyRepository;
    private final WorkoutLogRepository workoutRepository;
    private final MemberMembershipRepository membershipRepository;

    public String build(User member, MemberProfile profile, LocalDate today) {
        LocalDate from = today.minusDays(6);
        ProgressDto week = HealthSeries.progress("week", from, today,
                dailyRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAsc(member.getId(), from, today),
                workoutRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAscIdAsc(member.getId(), from, today),
                List.of(), profile);
        ProgressDto.DayPoint todayPoint = week.days().get(week.days().size() - 1);
        ProgressDto.Averages avg = week.averages();
        MemberCoverage coverage = MemberCoverage.of(membershipRepository.findByMemberIdOrderByStartDateDescIdDesc(member.getId()), today);

        StringJoiner c = new StringJoiner("; ");
        c.add("goal=" + (profile.getFitnessGoal() == null ? "not set" : profile.getFitnessGoal().name()));
        c.add("step_goal=" + profile.getStepGoal());
        c.add("sleep_goal_hours=" + BuddyTemplates.hours(profile.getSleepGoalMinutes()));
        c.add("water_goal_glasses=" + profile.getWaterGoal());
        c.add("logged_days_last_7=" + avg.loggedDays());
        c.add("avg_steps_7d=" + orNone(avg.steps()));
        c.add("avg_sleep_hours_7d=" + orNone(BuddyTemplates.hours(avg.sleepMinutes())));
        c.add("avg_water_glasses_7d=" + orNone(avg.waterGlasses()));
        c.add("avg_workout_minutes_7d=" + orNone(avg.workoutMinutes()));
        c.add("streak_days=" + StreakEngine.currentAsOf(profile.getCurrentStreak(), dailyRepository.findLastLogDate(member.getId()), today));
        c.add("today_logged=" + todayPoint.logged());
        if (todayPoint.logged()) {
            c.add("today_steps=" + orNone(todayPoint.steps()));
            c.add("today_sleep_hours=" + orNone(BuddyTemplates.hours(todayPoint.sleepMinutes())));
            c.add("today_water_glasses=" + orNone(todayPoint.waterGlasses()));
            c.add("today_workout_minutes=" + todayPoint.workoutMinutes());
        }
        c.add("membership_days_left=" + (coverage.paidUntil() == null || coverage.paidUntil().isBefore(today) ? "none"
                : ChronoUnit.DAYS.between(today, coverage.paidUntil())));
        c.add("weekday=" + today.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH));
        return c.toString();
    }

    /** Last week's numbers for the recap (no dates). */
    public static String week(WeeklySummaryDto s) {
        return new StringJoiner("; ")
                .add("logged_days=" + s.loggedDays())
                .add("total_steps=" + s.totalSteps())
                .add("workouts=" + s.workouts())
                .add("workout_minutes=" + s.workoutMinutes())
                .add("avg_steps=" + orNone(s.averages().steps()))
                .add("avg_sleep_hours=" + orNone(BuddyTemplates.hours(s.averages().sleepMinutes())))
                .add("avg_water_glasses=" + orNone(s.averages().waterGlasses()))
                .add("days_step_goal_met=" + s.goalDays().steps())
                .add("days_sleep_goal_met=" + s.goalDays().sleep())
                .add("streak_days=" + s.currentStreak())
                .toString();
    }

    private static String orNone(Object value) {
        return value == null ? "none" : value.toString();
    }
}
