package com.pulseport.health;

import com.pulseport.auth.User;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.MemberProfileRepository;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Streaks and badges (spec 2 glossary, 4.4, 8.x StreakEngine, Appendix B). A streak counts
 * consecutive logged days (a day with a daily log row; a workout always creates one) in the gym
 * timezone. Today not logged yet does not break it; a missed yesterday does. Streaks are recomputed
 * from the logged days on every log, so a back-filled day inside the 7-day edit window (D18)
 * repairs a streak. The longest streak never goes down. Badges are earned once and never taken back.
 */
@Component
@RequiredArgsConstructor
public class StreakEngine {

    static final int STEPS_10K = 10_000;
    static final int SLEEP_CHAMP_DAYS = 7;
    static final int WORKOUTS_FOR_BADGE = 20;
    static final int COMEBACK_INACTIVE_DAYS = 7;

    private final DailyHealthLogRepository dailyRepository;
    private final WorkoutLogRepository workoutRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final MemberBadgeRepository badgeRepository;
    private final NotificationService notificationService;
    private final Clock clock;

    public record Streak(int current, int longest) {}

    /**
     * Recomputes the member's streaks and awards new badges, each with an in-app BADGE_EARNED
     * notification (Appendix C). Runs in the caller's transaction, after a log was saved.
     */
    @Transactional
    public void refresh(User member, LocalDate today) {
        MemberProfile profile = memberProfileRepository.findById(member.getId()).orElse(null);
        if (profile == null) {
            return; // logging needs consent, which creates the profile; nothing to keep otherwise
        }
        List<LoggedDay> days = dailyRepository.findLoggedDays(member.getId());
        Streak streak = streak(days.stream().map(LoggedDay::date).toList(), today);
        profile.setCurrentStreak(streak.current());
        profile.setLongestStreak(Math.max(profile.getLongestStreak(), streak.longest()));
        memberProfileRepository.save(profile);

        Set<BadgeCode> owned = badgeRepository.findByMemberIdOrderByEarnedAtAscIdAsc(member.getId()).stream()
                .map(MemberBadge::getBadgeCode).collect(Collectors.toSet());
        Set<BadgeCode> earned = earned(days, workoutRepository.countByMemberId(member.getId()), profile.getSleepGoalMinutes(),
                profile.getLongestStreak());
        Instant now = Instant.now(clock);
        for (BadgeCode code : earned) {
            if (!owned.contains(code) && badgeRepository.insertIfAbsent(member.getGymId(), member.getId(), code.name(), now) == 1) {
                notificationService.notify(member, NotificationType.BADGE_EARNED, "Badge earned: " + code.title(),
                        "You earned the " + code.title() + " badge. " + code.howToEarn(), "BADGE_EARNED:" + code.name(), false);
            }
        }
    }

    /** The streak to show: the stored one, or 0 once a whole day has passed without a log. */
    public static int currentAsOf(int storedCurrent, LocalDate lastLogged, LocalDate today) {
        return lastLogged != null && !lastLogged.isBefore(today.minusDays(1)) ? storedCurrent : 0;
    }

    /** @param dates distinct logged days, oldest first; days after today are ignored */
    public static Streak streak(List<LocalDate> dates, LocalDate today) {
        int run = 0;
        int longest = 0;
        LocalDate previous = null;
        for (LocalDate d : dates) {
            if (d.isAfter(today)) {
                break;
            }
            run = previous != null && previous.plusDays(1).equals(d) ? run + 1 : 1;
            longest = Math.max(longest, run);
            previous = d;
        }
        int current = previous != null && !previous.isBefore(today.minusDays(1)) ? run : 0;
        return new Streak(current, longest);
    }

    /** Badges the data qualifies for (Appendix B). @param days logged days, oldest first */
    static Set<BadgeCode> earned(List<LoggedDay> days, long workouts, int sleepGoalMinutes, int longestStreak) {
        Set<BadgeCode> codes = EnumSet.noneOf(BadgeCode.class);
        if (!days.isEmpty()) {
            codes.add(BadgeCode.FIRST_LOG);
        }
        if (longestStreak >= 3) {
            codes.add(BadgeCode.STREAK_3);
        }
        if (longestStreak >= 7) {
            codes.add(BadgeCode.STREAK_7);
        }
        if (longestStreak >= 30) {
            codes.add(BadgeCode.STREAK_30);
        }
        if (days.stream().anyMatch(d -> d.steps() != null && d.steps() >= STEPS_10K)) {
            codes.add(BadgeCode.STEPS_10K);
        }
        List<LocalDate> sleepGoalDays = days.stream()
                .filter(d -> d.sleepMinutes() != null && d.sleepMinutes() >= sleepGoalMinutes).map(LoggedDay::date).toList();
        if (longestRun(sleepGoalDays) >= SLEEP_CHAMP_DAYS) {
            codes.add(BadgeCode.SLEEP_CHAMP_7);
        }
        if (workouts >= WORKOUTS_FOR_BADGE) {
            codes.add(BadgeCode.WORKOUT_20);
        }
        for (int i = 1; i < days.size(); i++) {
            if (ChronoUnit.DAYS.between(days.get(i - 1).date(), days.get(i).date()) - 1 >= COMEBACK_INACTIVE_DAYS) {
                codes.add(BadgeCode.COMEBACK);
                break;
            }
        }
        return codes;
    }

    static int longestRun(List<LocalDate> dates) {
        return dates.isEmpty() ? 0 : streak(dates, dates.get(dates.size() - 1)).longest();
    }
}
