package com.pulseport.health;

import com.pulseport.auth.User;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.health.dto.MemberHealthDto;
import com.pulseport.health.dto.ProgressDto;
import com.pulseport.health.dto.WeightDto;
import com.pulseport.member.MemberProfileRepository;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.ScopedMembers;
import com.pulseport.membership.MembershipService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A member's activity for the Gym Owner and Branch Admin (M3.3). Scope is the member's CURRENT
 * branch (D5): after a transfer the new branch sees the whole history. Sleep only as an average (D14).
 */
@Service
@RequiredArgsConstructor
public class StaffHealthService {

    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 92;
    static final int RECENT_WORKOUTS = 10;

    private final ScopedMembers scopedMembers;
    private final MemberProfileRepository memberProfileRepository;
    private final MembershipService membershipService;
    private final DailyHealthLogRepository dailyRepository;
    private final WorkoutLogRepository workoutRepository;
    private final WeightLogRepository weightRepository;
    private final WorkoutTypeRepository workoutTypeRepository;
    private final ExerciseCatalog exerciseCatalog;

    @Transactional(readOnly = true)
    public MemberHealthDto health(Long memberId, LocalDate from, LocalDate to) {
        User member = scopedMembers.require(memberId);
        LocalDate end = to != null ? to : membershipService.today();
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS - 1L);
        if (start.isAfter(end) || start.isBefore(end.minusDays(MAX_DAYS - 1L))) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Choose a range of at most 92 days, with from before to",
                    List.of(new ApiResponse.FieldErrorItem("from", "At most 92 days, from before to")));
        }
        List<DailyHealthLog> logs = dailyRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAsc(memberId, start, end);
        List<WorkoutLog> workouts = workoutRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAscIdAsc(memberId, start, end);
        List<ProgressDto.DayPoint> points = HealthSeries.days(start, end, logs, workouts);
        ProgressDto.Averages averages = HealthSeries.averages(points.stream().filter(ProgressDto.DayPoint::logged).toList());

        List<WorkoutLog> recent = workoutRepository.findByMemberIdAndLogDateBetweenOrderByLogDateDescIdDesc(memberId, start, end,
                PageRequest.of(0, RECENT_WORKOUTS));
        Map<Long, WorkoutType> types = workoutTypeRepository.findAllById(recent.stream().map(WorkoutLog::getWorkoutTypeId).distinct().toList())
                .stream().collect(Collectors.toMap(WorkoutType::getId, Function.identity()));
        MemberProfile profile = memberProfileRepository.findById(memberId).orElse(null);

        return new MemberHealthDto(member.getId(), start, end, profile == null ? null : profile.getFitnessGoal(),
                points.stream().map(p -> new MemberHealthDto.DayPoint(p.date(), p.logged(), p.steps(), p.waterGlasses(),
                        p.caloriesBurned(), p.workoutMinutes())).toList(),
                averages,
                recent.stream().map(w -> MemberHealthService.workoutDto(w, types.get(w.getWorkoutTypeId()), exerciseCatalog.all())).toList(),
                weightRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAsc(memberId, start, end).stream()
                        .map(w -> new WeightDto(w.getLogDate(), w.getWeightKg())).toList());
    }
}
