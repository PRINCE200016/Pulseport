package com.pulseport.health;

import com.pulseport.auth.User;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.health.dto.BadgesDto;
import com.pulseport.health.dto.ProgressDto;
import com.pulseport.health.dto.WeeklySummaryDto;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.MemberProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** The member's own streaks, badges and weekly summary (M5.1). Always the caller's own data (D4). */
@Service
@RequiredArgsConstructor
public class MemberAchievementService {

    private final CurrentMember currentMember;
    private final DailyHealthLogRepository dailyRepository;
    private final WorkoutLogRepository workoutRepository;
    private final MemberBadgeRepository badgeRepository;

    @Transactional(readOnly = true)
    public BadgesDto badges() {
        User member = currentMember.user();
        MemberProfile profile = currentMember.profileOrDefault(member);
        List<MemberBadge> owned = badgeRepository.findByMemberIdOrderByEarnedAtAscIdAsc(member.getId());
        Set<BadgeCode> ownedCodes = owned.stream().map(MemberBadge::getBadgeCode).collect(Collectors.toSet());
        return new BadgesDto(currentStreak(member, profile), profile.getLongestStreak(),
                owned.stream().map(b -> new BadgesDto.EarnedBadge(b.getBadgeCode(), b.getBadgeCode().title(),
                        b.getBadgeCode().howToEarn(), b.getEarnedAt())).toList(),
                Arrays.stream(BadgeCode.values()).filter(c -> !ownedCodes.contains(c))
                        .map(c -> new BadgesDto.LockedBadge(c, c.title(), c.howToEarn())).toList());
    }

    /** @param week current (Monday to today) or last (the previous Monday to Sunday) */
    @Transactional(readOnly = true)
    public WeeklySummaryDto weeklySummary(String week) {
        User member = currentMember.user();
        MemberProfile profile = currentMember.profileOrDefault(member);
        LocalDate today = currentMember.today(member);
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate from;
        LocalDate to;
        switch (week == null ? "current" : week) {
            case "current" -> { from = monday; to = today; }
            case "last" -> { from = monday.minusWeeks(1); to = monday.minusDays(1); }
            default -> throw new BusinessException(ErrorCode.VALIDATION_ERROR, "week must be current or last",
                    List.of(new ApiResponse.FieldErrorItem("week", "week must be current or last")));
        }
        List<WorkoutLog> workouts = workoutRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAscIdAsc(member.getId(), from, to);
        ProgressDto progress = HealthSeries.progress(week == null ? "current" : week, from, to,
                dailyRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAsc(member.getId(), from, to), workouts,
                List.of(), profile);
        List<ProgressDto.DayPoint> days = progress.days();
        return new WeeklySummaryDto(progress.range(), from, to, progress.averages().loggedDays(),
                days.stream().map(ProgressDto.DayPoint::steps).filter(Objects::nonNull).mapToLong(Integer::longValue).sum(),
                workouts.size(), days.stream().mapToInt(ProgressDto.DayPoint::workoutMinutes).sum(),
                days.stream().mapToInt(ProgressDto.DayPoint::caloriesBurned).sum(), progress.averages(), progress.goalDays(),
                currentStreak(member, profile), profile.getLongestStreak());
    }

    private int currentStreak(User member, MemberProfile profile) {
        return StreakEngine.currentAsOf(profile.getCurrentStreak(), dailyRepository.findLastLogDate(member.getId()),
                currentMember.today(member));
    }
}
