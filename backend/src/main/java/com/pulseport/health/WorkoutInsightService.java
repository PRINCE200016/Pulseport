package com.pulseport.health;

import com.pulseport.attendance.Attendance;
import com.pulseport.attendance.AttendanceRepository;
import com.pulseport.auth.User;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.fitplan.FitPlanService;
import com.pulseport.fitplan.PlanContent;
import com.pulseport.health.dto.WorkoutInsightDtos.BalanceDto;
import com.pulseport.health.dto.WorkoutInsightDtos.ExerciseDto;
import com.pulseport.health.dto.WorkoutInsightDtos.LastExercise;
import com.pulseport.health.dto.WorkoutInsightDtos.PlanExercise;
import com.pulseport.health.dto.WorkoutInsightDtos.SuggestDto;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.ScopedMembers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The post-workout quick log helpers (D91) and the body-part balance (D92): the exercise catalogue,
 * what to prefill for a day (duration from the visit, parts from the plan or the same weekday last
 * week, the last sets of the plan's exercises) and the balance over 7 or 30 days. Read only.
 */
@Service
@RequiredArgsConstructor
public class WorkoutInsightService {

    /** How far back "same as last time" looks. */
    static final int HISTORY_DAYS = 180;

    private final CurrentMember currentMember;
    private final ScopedMembers scopedMembers;
    private final WorkoutLogRepository workoutRepository;
    private final AttendanceRepository attendanceRepository;
    private final ExerciseCatalog catalog;
    private final FitPlanService fitPlanService;

    @Transactional(readOnly = true)
    public List<ExerciseDto> exercises(BodyPart bodyPart) {
        return catalog.active(bodyPart).stream()
                .map(e -> new ExerciseDto(e.getId(), e.getName(), e.getNameHi(), e.getBodyPart(), e.getSecondaryPart())).toList();
    }

    @Transactional(readOnly = true)
    public SuggestDto suggest(LocalDate date) {
        User member = currentMember.user();
        LocalDate today = currentMember.today(member);
        LocalDate day = date == null ? today : date;
        if (day.isAfter(today)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "That day has not happened yet",
                    List.of(new ApiResponse.FieldErrorItem("date", "That day has not happened yet")));
        }
        List<WorkoutLog> logged = logged(workoutRepository.findByMemberIdAndLogDateOrderByIdAsc(member.getId(), day));
        Long alreadyLogged = logged.isEmpty() ? null : logged.get(logged.size() - 1).getId();

        List<PlanExercise> planExercises = new ArrayList<>();
        Set<BodyPart> parts = EnumSet.noneOf(BodyPart.class);
        Optional<PlanContent.Day> planDay = fitPlanService.planDay(member, day);
        planDay.ifPresent(d -> d.exercises().forEach(x -> {
            Optional<Exercise> match = catalog.match(x.name());
            match.ifPresent(e -> parts.add(e.getBodyPart()));
            planExercises.add(new PlanExercise(match.map(Exercise::getId).orElse(null), x.name(), x.sets(), x.reps()));
        }));
        String from = parts.isEmpty() ? null : "PLAN";
        if (parts.isEmpty()) {
            logged(workoutRepository.findByMemberIdAndLogDateOrderByIdAsc(member.getId(), day.minusDays(7)))
                    .forEach(w -> parts.addAll(w.getBodyParts()));
            if (!parts.isEmpty()) from = "LAST_WEEK";
        }

        List<Long> ids = planExercises.stream().map(PlanExercise::exerciseId).filter(Objects::nonNull).distinct().toList();
        Map<Long, LastExercise> last = new LinkedHashMap<>();
        if (!ids.isEmpty()) {
            for (Object[] row : workoutRepository.findExerciseHistory(member.getId(), ids, day.minusDays(HISTORY_DAYS), day)) {
                Long id = (Long) row[0];
                last.putIfAbsent(id, new LastExercise(id, row[1] == null ? null : ((Number) row[1]).intValue(),
                        row[2] == null ? null : ((Number) row[2]).intValue(), (BigDecimal) row[3], (LocalDate) row[4]));
            }
        }
        return new SuggestDto(day, alreadyLogged, visitMinutes(member, day), List.copyOf(parts), from, planExercises,
                ids.stream().filter(last::containsKey).map(last::get).toList());
    }

    @Transactional(readOnly = true)
    public BalanceDto myBalance(Integer days) {
        User member = currentMember.user();
        return balance(member, currentMember.today(member), window(days));
    }

    /** The same balance for staff (D92); 404 outside the caller's scope. */
    @Transactional(readOnly = true)
    public BalanceDto memberBalance(Long memberId, Integer days) {
        User member = scopedMembers.require(memberId);
        return balance(member, currentMember.today(member), window(days));
    }

    private BalanceDto balance(User member, LocalDate today, int days) {
        List<WorkoutBalance.Session> sessions = logged(workoutRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAscIdAsc(
                member.getId(), today.minusDays(days - 1L), today)).stream()
                .map(w -> new WorkoutBalance.Session(w.getLogDate(), w.getDurationMinutes(), Set.copyOf(w.getBodyParts()))).toList();
        Map<BodyPart, LocalDate> lastDates = new EnumMap<>(BodyPart.class);
        for (Object[] row : workoutRepository.findLastDateByBodyPart(member.getId(), today)) {
            lastDates.put((BodyPart) row[0], (LocalDate) row[1]);
        }
        return WorkoutBalance.compute(today, days, sessions, lastDates, workoutRepository.findLastLoggedDate(member.getId(), today));
    }

    /** Minutes of the day's first visit with punch-in and punch-out, rounded to 5 (5 to 600), else null. */
    private Integer visitMinutes(User member, LocalDate day) {
        ZoneId zone = currentMember.zone(member);
        for (Attendance a : attendanceRepository.findByMemberIdAndCheckInAtGreaterThanEqualAndCheckInAtLessThanOrderByCheckInAtAsc(
                member.getId(), day.atStartOfDay(zone).toInstant(), day.plusDays(1).atStartOfDay(zone).toInstant())) {
            if (a.getCheckOutAt() == null || !a.getCheckOutAt().isAfter(a.getCheckInAt())) continue;
            long minutes = Duration.between(a.getCheckInAt(), a.getCheckOutAt()).toMinutes();
            return (int) Math.min(600, Math.max(5, Math.round(minutes / 5.0) * 5));
        }
        return null;
    }

    /** Sessions the member logged (synced phone workouts have no parts and are left out). */
    private static List<WorkoutLog> logged(List<WorkoutLog> workouts) {
        return workouts.stream().filter(w -> w.getSource() != LogSource.MOBILE_APP).toList();
    }

    private static int window(Integer days) {
        if (days == null) return 30;
        if (days != 7 && days != 30) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "days must be 7 or 30",
                    List.of(new ApiResponse.FieldErrorItem("days", "days must be 7 or 30")));
        }
        return days;
    }
}
