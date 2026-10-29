package com.pulseport.health;

import com.pulseport.auth.User;
import com.pulseport.buddy.BuddyMessageService;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.health.dto.DailyLogRequest;
import com.pulseport.health.dto.DayLogDto;
import com.pulseport.health.dto.ProgressDto;
import com.pulseport.health.dto.WeightDto;
import com.pulseport.health.dto.WeightRequest;
import com.pulseport.health.dto.WorkoutDto;
import com.pulseport.health.dto.WorkoutRequest;
import com.pulseport.health.dto.WorkoutUpdateRequest;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.MemberProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The member's own health data (spec 4.4, M3.2): daily log, workouts, weights and progress. Always
 * the caller's own rows (D4); someone else's workout id is 404.
 * <ul>
 *   <li>Writing needs health-data consent (D17, CONSENT_REQUIRED) and a date in the last 7 days,
 *       today included (D18).</li>
 *   <li>Calories are always calculated (D13): a workout's calories when it is saved; the day's
 *       total on every change of steps, workouts or weight.</li>
 *   <li>Saving a day or adding a workout updates the streaks and badges (spec 4.4 step 4).</li>
 *   <li>Saving a day, adding a workout or saving a weight returns Pulsy's reaction (M5.2).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class MemberHealthService {

    /** D18: today and the six days before it can be edited. */
    public static final int EDIT_WINDOW_DAYS = 7;

    private final CurrentMember currentMember;
    private final DailyHealthLogRepository dailyRepository;
    private final WorkoutLogRepository workoutRepository;
    private final WeightLogRepository weightRepository;
    private final WorkoutTypeRepository workoutTypeRepository;
    private final CalorieEngine calorieEngine;
    private final StreakEngine streakEngine;
    private final BuddyMessageService buddyMessages;
    private final Clock clock;

    /** Today in the member's gym timezone. */
    @Transactional(readOnly = true)
    public LocalDate today() {
        return currentMember.today(currentMember.user());
    }

    @Transactional(readOnly = true)
    public DayLogDto day(LocalDate date) {
        User member = currentMember.user();
        LocalDate today = currentMember.today(member);
        if (date.isAfter(today)) {
            throw fieldError("date", "That day has not happened yet");
        }
        return dayDto(member, date, today);
    }

    @Transactional
    public DayLogDto saveDay(LocalDate date, DailyLogRequest request) {
        User member = currentMember.user();
        LocalDate today = requireWritable(member, date);
        BuddyMessageService.Before before = buddyMessages.before(member.getId(), date);
        DailyHealthLog log = dailyRepository.findByMemberIdAndLogDate(member.getId(), date)
                .orElseGet(() -> newLog(member, date));
        boolean stepsKeptFromPhone = log.getStepsSource() == LogSource.MOBILE_APP && Objects.equals(log.getSteps(), request.steps());
        Integer sleepBefore = log.getSleepMinutes();
        LogSource sleepSourceBefore = log.getSleepSource();
        log.setSteps(request.steps());
        log.setStepsSource(request.steps() == null ? null : stepsKeptFromPhone ? LogSource.MOBILE_APP : LogSource.MANUAL);
        applySleep(log, request);
        // Saving the form with the phone's value unchanged keeps it from the phone (M7.12)
        log.setSleepSource(log.getSleepMinutes() == null ? null
                : sleepSourceBefore == LogSource.MOBILE_APP && Objects.equals(sleepBefore, log.getSleepMinutes()) ? LogSource.MOBILE_APP : LogSource.MANUAL);
        log.setWaterGlasses(request.waterGlasses() == null ? null : request.waterGlasses().shortValue());
        log.setMood(request.mood() == null ? null : request.mood().shortValue());
        log.setSource(LogSource.MANUAL);
        log.setUpdatedAt(Instant.now(clock));
        dailyRepository.save(log);
        recalculate(member, date);
        streakEngine.refresh(member, today);
        return dayDto(member, date, today).withBuddyReaction(buddyMessages.afterLog(member, date, before));
    }

    @Transactional
    public WorkoutDto addWorkout(WorkoutRequest request) {
        User member = currentMember.user();
        LocalDate today = requireWritable(member, request.date());
        WorkoutType type = activeType(request.workoutTypeId());
        BuddyMessageService.Before before = buddyMessages.before(member.getId(), request.date());
        WorkoutLog workout = workoutRepository.save(WorkoutLog.builder()
                .gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .logDate(request.date()).workoutTypeId(type.getId()).durationMinutes(request.durationMinutes().shortValue())
                .caloriesBurned(CalorieEngine.workoutCalories(type.getMetValue(), calorieEngine.weightOn(member.getId(), request.date()),
                        request.durationMinutes()))
                .source(LogSource.MANUAL).createdAt(Instant.now(clock)).build());
        recalculate(member, request.date());
        streakEngine.refresh(member, today);
        return workoutDto(workout, type).withBuddyReaction(buddyMessages.afterLog(member, request.date(), before));
    }

    @Transactional
    public WorkoutDto updateWorkout(Long id, WorkoutUpdateRequest request) {
        User member = currentMember.user();
        WorkoutLog workout = ownWorkout(member, id);
        requireWritable(member, workout.getLogDate());
        WorkoutType type = activeType(request.workoutTypeId());
        workout.setWorkoutTypeId(type.getId());
        workout.setDurationMinutes(request.durationMinutes().shortValue());
        workout.setCaloriesBurned(CalorieEngine.workoutCalories(type.getMetValue(),
                calorieEngine.weightOn(member.getId(), workout.getLogDate()), request.durationMinutes()));
        workout.setUpdatedAt(Instant.now(clock));
        workoutRepository.save(workout);
        recalculate(member, workout.getLogDate());
        return workoutDto(workout, type);
    }

    @Transactional
    public void deleteWorkout(Long id) {
        User member = currentMember.user();
        WorkoutLog workout = ownWorkout(member, id);
        requireWritable(member, workout.getLogDate());
        workoutRepository.delete(workout);
        workoutRepository.flush();
        recalculate(member, workout.getLogDate());
    }

    @Transactional(readOnly = true)
    public List<WeightDto> weights(LocalDate from, LocalDate to) {
        User member = currentMember.user();
        LocalDate today = currentMember.today(member);
        LocalDate end = to != null ? to : today;
        LocalDate start = from != null ? from : end.minusDays(89);
        if (start.isAfter(end) || start.isBefore(end.minusDays(366))) {
            throw fieldError("from", "Choose a range of at most one year, with from before to");
        }
        return weightRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAsc(member.getId(), start, end).stream()
                .map(w -> new WeightDto(w.getLogDate(), w.getWeightKg())).toList();
    }

    /**
     * Saves the weight of a day (replacing an earlier entry for that day) and recalculates the step
     * calories of the editable days it applies to. Saved workout calories are kept (spec 8.4).
     */
    @Transactional
    public WeightDto saveWeight(WeightRequest request) {
        User member = currentMember.user();
        LocalDate today = requireWritable(member, request.date());
        WeightLog weight = weightRepository.findByMemberIdAndLogDate(member.getId(), request.date())
                .orElseGet(() -> WeightLog.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                        .memberId(member.getId()).logDate(request.date()).createdAt(Instant.now(clock)).build());
        weight.setWeightKg(request.weightKg());
        weight.setSource(LogSource.MANUAL);
        weight.setUpdatedAt(Instant.now(clock));
        weightRepository.save(weight);
        weightRepository.flush();
        for (LocalDate d = request.date(); !d.isAfter(today); d = d.plusDays(1)) {
            recalculate(member, d);
        }
        return new WeightDto(weight.getLogDate(), weight.getWeightKg(), buddyMessages.afterWeight(member));
    }

    /** @param range week (7 days), month (30 days) or 3months (90 days), each ending today */
    @Transactional(readOnly = true)
    public ProgressDto progress(String range) {
        int days = switch (range == null ? "week" : range) {
            case "week" -> 7;
            case "month" -> 30;
            case "3months" -> 90;
            default -> throw fieldError("range", "range must be week, month or 3months");
        };
        User member = currentMember.user();
        MemberProfile profile = currentMember.profileOrDefault(member);
        LocalDate to = currentMember.today(member);
        LocalDate from = to.minusDays(days - 1L);
        return HealthSeries.progress(range == null ? "week" : range, from, to,
                dailyRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAsc(member.getId(), from, to),
                workoutRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAscIdAsc(member.getId(), from, to),
                weightRepository.findByMemberIdAndLogDateBetweenOrderByLogDateAsc(member.getId(), from, to),
                profile);
    }

    /** Recalculates and stores the day's total; creates the day row when workouts exist without one. */
    void recalculate(User member, LocalDate date) {
        List<WorkoutLog> workouts = workoutRepository.findByMemberIdAndLogDateOrderByIdAsc(member.getId(), date);
        DailyHealthLog log = dailyRepository.findByMemberIdAndLogDate(member.getId(), date).orElse(null);
        if (log == null && workouts.isEmpty()) {
            return;
        }
        if (log == null) {
            log = newLog(member, date);
        }
        log.setTotalCaloriesBurned(CalorieEngine.dailyTotal(log.getSteps(), calorieEngine.weightOn(member.getId(), date), workouts));
        dailyRepository.save(log);
    }

    private DayLogDto dayDto(User member, LocalDate date, LocalDate today) {
        DailyHealthLog log = dailyRepository.findByMemberIdAndLogDate(member.getId(), date).orElse(null);
        List<WorkoutLog> workouts = workoutRepository.findByMemberIdAndLogDateOrderByIdAsc(member.getId(), date);
        Map<Long, WorkoutType> types = types(workouts);
        BigDecimal weight = calorieEngine.weightOn(member.getId(), date);
        int stepCalories = CalorieEngine.stepCalories(log == null ? null : log.getSteps(), weight);
        int workoutCalories = workouts.stream().mapToInt(WorkoutLog::getCaloriesBurned).sum();
        boolean editable = !date.isAfter(today) && date.isAfter(today.minusDays(EDIT_WINDOW_DAYS));
        return new DayLogDto(date, log == null ? null : log.getSteps(), log == null ? null : log.getSleepStart(),
                log == null ? null : log.getSleepEnd(), log == null ? null : log.getSleepMinutes(),
                log == null || log.getWaterGlasses() == null ? null : log.getWaterGlasses().intValue(),
                stepCalories, workoutCalories, log == null ? workoutCalories : log.getTotalCaloriesBurned(), weight,
                workouts.stream().map(w -> workoutDto(w, types.get(w.getWorkoutTypeId()))).toList(), editable, null,
                log != null && log.getStepsSource() == LogSource.MOBILE_APP, log != null && log.getSleepSource() == LogSource.MOBILE_APP,
                log == null || log.getRestingHeartRate() == null ? null : log.getRestingHeartRate().intValue(),
                log == null ? null : log.getActiveCalories(), log == null || log.getMood() == null ? null : log.getMood().intValue());
    }

    /** Sleep from start and end (minutes calculated), or minutes alone; both null clears it. */
    private static void applySleep(DailyHealthLog log, DailyLogRequest request) {
        if (request.sleepStart() != null || request.sleepEnd() != null) {
            if (request.sleepStart() == null || request.sleepEnd() == null) {
                throw fieldError("sleepEnd", "Give both sleep start and sleep end, or only sleep minutes");
            }
            Instant start = request.sleepStart().toInstant();
            Instant end = request.sleepEnd().toInstant();
            long minutes = Duration.between(start, end).toMinutes();
            if (minutes <= 0 || minutes > 1440) {
                throw fieldError("sleepEnd", "Sleep end must be after sleep start and at most 24 hours later");
            }
            log.setSleepStart(start);
            log.setSleepEnd(end);
            log.setSleepMinutes((int) minutes);
        } else {
            log.setSleepStart(null);
            log.setSleepEnd(null);
            log.setSleepMinutes(request.sleepMinutes());
        }
    }

    /** Consent (D17) and the edit window (D18); returns today. */
    private LocalDate requireWritable(User member, LocalDate date) {
        currentMember.requireHealthConsent(currentMember.profileOrDefault(member));
        LocalDate today = currentMember.today(member);
        if (date.isAfter(today)) {
            throw fieldError("date", "That day has not happened yet");
        }
        if (!date.isAfter(today.minusDays(EDIT_WINDOW_DAYS))) {
            throw fieldError("date", "Only the last 7 days can be changed");
        }
        return today;
    }

    private WorkoutLog ownWorkout(User member, Long id) {
        return workoutRepository.findById(id).filter(w -> Objects.equals(w.getMemberId(), member.getId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Workout not found"));
    }

    private WorkoutType activeType(Long id) {
        return workoutTypeRepository.findById(id).filter(t -> Boolean.TRUE.equals(t.getActive()))
                .orElseThrow(() -> fieldError("workoutTypeId", "Choose an active workout type"));
    }

    private DailyHealthLog newLog(User member, LocalDate date) {
        return DailyHealthLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .logDate(date).createdAt(Instant.now(clock)).build();
    }

    private Map<Long, WorkoutType> types(List<WorkoutLog> workouts) {
        List<Long> ids = new ArrayList<>(workouts.stream().map(WorkoutLog::getWorkoutTypeId).distinct().toList());
        return workoutTypeRepository.findAllById(ids).stream().collect(Collectors.toMap(WorkoutType::getId, Function.identity()));
    }

    static WorkoutDto workoutDto(WorkoutLog w, WorkoutType type) {
        return new WorkoutDto(w.getId(), w.getLogDate(), w.getWorkoutTypeId(), type != null ? type.getName() : null,
                w.getDurationMinutes(), w.getCaloriesBurned(), w.getSource(), w.getCreatedAt());
    }

    private static BusinessException fieldError(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }
}
