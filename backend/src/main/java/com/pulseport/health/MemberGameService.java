package com.pulseport.health;

import com.pulseport.attendance.AttendanceRepository;
import com.pulseport.auth.User;
import com.pulseport.fitplan.FitPlanService;
import com.pulseport.fitplan.PlanDtos.CompletionDto;
import com.pulseport.fitplan.WorkoutCompletionRepository;
import com.pulseport.health.dto.GameDto;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.MemberProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * The member game (D87): level, XP, streak and stats derived from existing data, nothing stored.
 * Reads the member's whole history once per source (one row per day each): daily logs, weights,
 * plan workout ticks, logged workouts (D91) and visits; then {@link GameEngine} adds it up. Strength
 * reuses the D78 completion numbers of the last 30 days.
 */
@Service
@RequiredArgsConstructor
public class MemberGameService {

    private final CurrentMember currentMember;
    private final DailyHealthLogRepository dailyRepository;
    private final WeightLogRepository weightRepository;
    private final WorkoutLogRepository workoutRepository;
    private final WorkoutCompletionRepository completionRepository;
    private final AttendanceRepository attendanceRepository;
    private final FitPlanService fitPlanService;

    @Transactional(readOnly = true)
    public GameDto mine() {
        User member = currentMember.user();
        return compute(member, currentMember.today(member));
    }

    /** The game as it stood at the end of {@code today} for any member (the member reports, D97: XP and level change). */
    @Transactional(readOnly = true)
    public GameDto compute(User member, LocalDate today) {
        ZoneId zone = currentMember.zone(member);
        MemberProfile profile = currentMember.profileOrDefault(member);
        Long id = member.getId();

        List<LocalDate> visitDays = attendanceRepository.findCheckInTimes(id, today.plusDays(1).atStartOfDay(zone).toInstant())
                .stream().map(t -> t.atZone(zone).toLocalDate()).toList();
        CompletionDto completion = fitPlanService.myCompletion(member, today);
        int strength = completion.planned30() == 0 ? 0 : (int) Math.round(completion.done30() * 100.0 / completion.planned30());

        return GameEngine.compute(today, dailyRepository.findGameDays(id, today), visitDays,
                workoutDays(id, today), weightRepository.findLogDates(id, today),
                new GameEngine.Goals(profile.getStepGoal(), profile.getSleepGoalMinutes(), profile.getWaterGoal()), strength);
    }

    /** Days with the plan workout ticked or a workout logged (not synced); the engine counts a day once (D91). */
    private List<LocalDate> workoutDays(Long memberId, LocalDate today) {
        List<LocalDate> days = new ArrayList<>(completionRepository.findDoneDates(memberId, today));
        days.addAll(workoutRepository.findLoggedDates(memberId, today));
        return days;
    }
}
