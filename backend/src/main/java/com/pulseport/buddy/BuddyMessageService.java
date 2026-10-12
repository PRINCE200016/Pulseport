package com.pulseport.buddy;

import com.pulseport.auth.User;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.health.WorkoutLogRepository;
import com.pulseport.member.BuddyLanguage;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.MemberProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * What Pulsy says on Home and after a log (spec 10.2, D36, M5.2), always from templates.
 * <ul>
 *   <li>Home, nothing logged today: COMEBACK after more than 7 days without a log, else the MORNING
 *       greeting chosen with yesterday's data. So the first visit of the day (gym timezone) is a
 *       greeting, derived without stored state.</li>
 *   <li>Home after logging today: STREAK on a milestone streak, GOAL_HIT when a daily goal is met,
 *       else a LOG_REACTION to today's data.</li>
 *   <li>After a log: STREAK when this log raised the streak to a milestone, GOAL_HIT when it newly
 *       met a daily goal, else a LOG_REACTION to that day's data (weights: a neutral one).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class BuddyMessageService {

    /** More days than this since the last log make Home show a comeback message (as M5.4). */
    static final int COMEBACK_AFTER_DAYS = 7;

    private final BuddyTemplateEngine engine;
    private final DailyHealthLogRepository dailyRepository;
    private final WorkoutLogRepository workoutRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final Clock clock;

    /** The state of a day before a log changes it; take it before saving. */
    public record Before(int streak, boolean goalMet) {}

    /** Streaks Pulsy celebrates: day 3, every 7th day and every 30th day. */
    public static boolean streakMilestone(int days) {
        return days == 3 || days > 0 && (days % 7 == 0 || days % 30 == 0);
    }

    /** One of the daily goals (steps, sleep, water) is met on that log. */
    public static boolean goalMet(DailyHealthLog log, MemberProfile p) {
        return log != null && (reached(log.getSteps(), p.getStepGoal()) || reached(log.getSleepMinutes(), p.getSleepGoalMinutes())
                || reached(log.getWaterGlasses() == null ? null : log.getWaterGlasses().intValue(), p.getWaterGoal()));
    }

    public String home(User member, MemberProfile profile, LocalDate today, DailyHealthLog todayLog, int todayWorkouts, int streak,
                       LocalDate lastLogged) {
        long seed = member.getId() * 31 + today.toEpochDay();
        Map<String, Object> vars = vars(profile, streak);
        if (todayLog != null || todayWorkouts > 0) {
            return react(profile, todayLog, todayWorkouts, streakMilestone(streak), goalMet(todayLog, profile), vars, seed);
        }
        long since = lastLogged == null ? 0 : ChronoUnit.DAYS.between(lastLogged, today);
        if (since > COMEBACK_AFTER_DAYS) {
            vars.put("days", since);
            return engine.pick(BuddyCategory.COMEBACK, profile.getBuddyLanguage(), Set.of(BuddyCondition.ANY), vars, seed);
        }
        DailyHealthLog yesterday = lastLogged == null ? null
                : dailyRepository.findByMemberIdAndLogDate(member.getId(), today.minusDays(1)).orElse(null);
        if (yesterday != null && yesterday.getSteps() != null) {
            vars.put("steps", yesterday.getSteps());
        }
        return engine.pick(BuddyCategory.MORNING, profile.getBuddyLanguage(), yesterday == null ? Set.of(BuddyCondition.ANY)
                : BuddyCondition.of(yesterday.getSteps(), yesterday.getSleepMinutes(), water(yesterday), 0), vars, seed);
    }

    public Before before(Long memberId, LocalDate date) {
        MemberProfile profile = memberProfileRepository.findById(memberId).orElse(null);
        if (profile == null) {
            return new Before(0, false);
        }
        return new Before(profile.getCurrentStreak(),
                goalMet(dailyRepository.findByMemberIdAndLogDate(memberId, date).orElse(null), profile));
    }

    /** The reaction to a saved day log or workout; call after the streak was refreshed. */
    public String afterLog(User member, LocalDate date, Before before) {
        MemberProfile profile = memberProfileRepository.findById(member.getId()).orElse(null);
        if (profile == null) {
            return null;
        }
        DailyHealthLog log = dailyRepository.findByMemberIdAndLogDate(member.getId(), date).orElse(null);
        int workouts = workoutRepository.findByMemberIdAndLogDateOrderByIdAsc(member.getId(), date).size();
        int streak = profile.getCurrentStreak();
        return react(profile, log, workouts, streak > before.streak() && streakMilestone(streak),
                goalMet(log, profile) && !before.goalMet(), vars(profile, streak), seed(member));
    }

    /** A neutral reaction to a weight entry: Pulsy never comments on weight (spec 10.1). */
    public String afterWeight(User member) {
        BuddyLanguage language = memberProfileRepository.findById(member.getId()).map(MemberProfile::getBuddyLanguage).orElse(null);
        return engine.pick(BuddyCategory.LOG_REACTION, language, Set.of(BuddyCondition.ANY), Map.of(), seed(member));
    }

    private String react(MemberProfile profile, DailyHealthLog log, int workouts, boolean streakMilestone, boolean goalHit,
                         Map<String, Object> vars, long seed) {
        BuddyLanguage language = profile.getBuddyLanguage();
        if (streakMilestone) {
            return engine.pick(BuddyCategory.STREAK, language, Set.of(BuddyCondition.ANY), vars, seed);
        }
        if (goalHit) {
            return engine.pick(BuddyCategory.GOAL_HIT, language, Set.of(BuddyCondition.ANY), vars, seed);
        }
        Integer steps = log == null ? null : log.getSteps();
        if (steps != null) {
            vars.put("steps", steps);
        }
        return engine.pick(BuddyCategory.LOG_REACTION, language,
                BuddyCondition.of(steps, log == null ? null : log.getSleepMinutes(), water(log), workouts), vars, seed);
    }

    private static Map<String, Object> vars(MemberProfile profile, int streak) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("buddy_name", profile.getBuddyName());
        vars.put("streak", streak);
        return vars;
    }

    /** Log reactions vary from one save to the next. */
    private long seed(User member) {
        return member.getId() + Instant.now(clock).getEpochSecond();
    }

    private static Integer water(DailyHealthLog log) {
        return log == null || log.getWaterGlasses() == null ? null : log.getWaterGlasses().intValue();
    }

    private static boolean reached(Integer value, Integer goal) {
        return value != null && goal != null && value >= goal;
    }
}
