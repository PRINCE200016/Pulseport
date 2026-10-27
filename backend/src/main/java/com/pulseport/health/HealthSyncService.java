package com.pulseport.health;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.health.dto.HealthSyncDtos.DeviceDto;
import com.pulseport.health.dto.HealthSyncDtos.DeviceRequest;
import com.pulseport.health.dto.HealthSyncDtos.KeptField;
import com.pulseport.health.dto.HealthSyncDtos.KeptManual;
import com.pulseport.health.dto.HealthSyncDtos.StatusDto;
import com.pulseport.health.dto.HealthSyncDtos.SyncDay;
import com.pulseport.health.dto.HealthSyncDtos.SyncExercise;
import com.pulseport.health.dto.HealthSyncDtos.SyncRequest;
import com.pulseport.health.dto.HealthSyncDtos.SyncResult;
import com.pulseport.member.CurrentMember;
import com.pulseport.platform.PlanFeature;
import com.pulseport.security.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Health data from the Android app (M7.12, D49, D55). The app sends daily totals read from Health
 * Connect, with the member's session when it opens and with a device token from the background job.
 * Phone values fill only what the member has not typed (D55); re-sending a day gives the same result.
 */
@Service
@RequiredArgsConstructor
public class HealthSyncService {

    private static final SecureRandom RANDOM = new SecureRandom();

    /** Health Connect exercise types and the platform workout type each becomes; others are "Other". */
    private static final Map<String, String> EXERCISE_TYPES = Map.ofEntries(
            Map.entry("WALKING", "Brisk walking"),
            Map.entry("RUNNING", "Running (8 km/h)"),
            Map.entry("RUNNING_TREADMILL", "Treadmill jogging"),
            Map.entry("BIKING", "Cycling (moderate)"),
            Map.entry("BIKING_STATIONARY", "Stationary bike (moderate)"),
            Map.entry("SWIMMING_POOL", "Swimming (moderate)"),
            Map.entry("SWIMMING_OPEN_WATER", "Swimming (moderate)"),
            Map.entry("YOGA", "Yoga"),
            Map.entry("PILATES", "Pilates"),
            Map.entry("STRENGTH_TRAINING", "Weight training (general)"),
            Map.entry("WEIGHTLIFTING", "Weight training (vigorous)"),
            Map.entry("HIGH_INTENSITY_INTERVAL_TRAINING", "Circuit training / HIIT"),
            Map.entry("ELLIPTICAL", "Cardio machines (elliptical)"),
            Map.entry("ROWING_MACHINE", "Rowing machine (moderate)"),
            Map.entry("STRETCHING", "Stretching"),
            Map.entry("DANCING", "Zumba / aerobic dance"),
            Map.entry("BADMINTON", "Sports (badminton)"));
    private static final String OTHER = "Other";

    private final CurrentMember currentMember;
    private final UserRepository userRepository;
    private final HealthSyncDeviceRepository deviceRepository;
    private final DailyHealthLogRepository dailyRepository;
    private final WorkoutLogRepository workoutRepository;
    private final WeightLogRepository weightRepository;
    private final WorkoutTypeRepository workoutTypeRepository;
    private final CalorieEngine calorieEngine;
    private final StreakEngine streakEngine;
    private final MemberHealthService healthService;
    private final PlanFeatureGuard planFeatureGuard;
    private final Clock clock;

    @Transactional(readOnly = true)
    public StatusDto status() {
        return status(currentMember.user());
    }

    /** Turns sync on for this phone: replaces any earlier device and returns its token once. */
    @Transactional
    public DeviceDto enable(DeviceRequest request) {
        User member = currentMember.user();
        planFeatureGuard.require(member.getGymId(), PlanFeature.HEALTH_SYNC);
        currentMember.requireHealthConsent(currentMember.profileOrDefault(member));
        revokeAll(member);
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String name = request == null || request.deviceName() == null || request.deviceName().isBlank() ? null : request.deviceName().trim();
        deviceRepository.save(HealthSyncDevice.builder().gymId(member.getGymId()).memberId(member.getId()).tokenHash(hash(token))
                .deviceName(name).createdAt(Instant.now(clock)).build());
        return new DeviceDto(token, status(member));
    }

    /** Turns sync off: the phone's token stops working. Values already synced stay. */
    @Transactional
    public StatusDto disable() {
        User member = currentMember.user();
        revokeAll(member);
        return status(member);
    }

    /** Sync with the member's session (the app on open). */
    @Transactional
    public SyncResult sync(SyncRequest request) {
        User member = currentMember.user();
        HealthSyncDevice device = deviceRepository.findByMemberIdAndRevokedAtIsNull(member.getId()).stream().findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Sync from phone is off. Turn it on in Settings."));
        return apply(member, device, request);
    }

    /** Sync from the background job with the phone's device token. */
    @Transactional
    public SyncResult syncWithDevice(String token, SyncRequest request) {
        HealthSyncDevice device = (token == null || token.isBlank() ? Optional.<HealthSyncDevice>empty()
                : deviceRepository.findByTokenHashAndRevokedAtIsNull(hash(token.trim())))
                .orElseThrow(() -> new BusinessException(ErrorCode.TOKEN_INVALID, "This phone is not set up to sync. Turn sync on in the app."));
        User member = userRepository.findById(device.getMemberId())
                .filter(u -> u.getRole() == Role.MEMBER && "ACTIVE".equals(u.getStatus()))
                .orElseThrow(() -> new BusinessException(ErrorCode.TOKEN_INVALID, "This account cannot sync"));
        return apply(member, device, request);
    }

    private SyncResult apply(User member, HealthSyncDevice device, SyncRequest request) {
        planFeatureGuard.require(member.getGymId(), PlanFeature.HEALTH_SYNC);
        currentMember.requireHealthConsent(currentMember.profileOrDefault(member));
        LocalDate today = currentMember.today(member);
        LocalDate oldest = today.minusDays(MemberHealthService.EDIT_WINDOW_DAYS - 1L);
        Map<String, WorkoutType> types = workoutTypeRepository.findAll().stream().filter(t -> Boolean.TRUE.equals(t.getActive()))
                .collect(Collectors.toMap(t -> t.getName().toLowerCase(Locale.ROOT), Function.identity(), (a, b) -> a));
        Counts counts = new Counts();
        LocalDate earliestWeight = null;
        for (SyncDay day : request.days().stream().sorted(Comparator.comparing(SyncDay::date)).toList()) {
            if (day.date().isAfter(today) || day.date().isBefore(oldest)) {
                counts.skipped++;
                continue;
            }
            counts.applied++;
            applyDay(member, day, counts);
            if (day.weightKg() != null && applyWeight(member, day.date(), day.weightKg(), counts)) {
                counts.weights++;
                if (earliestWeight == null) earliestWeight = day.date();
            }
            for (SyncExercise e : day.exercises() == null ? List.<SyncExercise>of() : day.exercises()) {
                if (addWorkout(member, day.date(), e, types)) counts.workouts++;
            }
        }
        workoutRepository.flush();
        weightRepository.flush();
        // A new weight changes the step calories of the days after it (spec 8.4)
        LocalDate from = request.days().stream().map(SyncDay::date).filter(d -> !d.isBefore(oldest)).min(LocalDate::compareTo).orElse(today);
        if (earliestWeight != null && earliestWeight.isBefore(from)) from = earliestWeight;
        for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
            healthService.recalculate(member, d);
        }
        streakEngine.refresh(member, today);
        Instant now = Instant.now(clock);
        device.setLastSyncAt(now);
        return new SyncResult(counts.applied, counts.skipped, counts.steps, counts.sleep, counts.weights, counts.workouts, now,
                List.copyOf(counts.keptManual));
    }

    private void applyDay(User member, SyncDay day, Counts counts) {
        boolean hasSleep = day.sleepMinutes() != null || (day.sleepStart() != null && day.sleepEnd() != null);
        boolean hasAny = day.steps() != null || hasSleep || day.restingHeartRate() != null || day.activeCalories() != null;
        DailyHealthLog log = dailyRepository.findByMemberIdAndLogDate(member.getId(), day.date()).orElse(null);
        if (log == null) {
            if (!hasAny) return;
            log = DailyHealthLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                    .logDate(day.date()).source(LogSource.MOBILE_APP).createdAt(Instant.now(clock)).build();
        }
        boolean changed = false;
        if (day.steps() != null && !fillable(log.getSteps(), log.getStepsSource()) && !Objects.equals(log.getSteps(), day.steps())) {
            counts.kept(day.date(), KeptField.STEPS);
        }
        if (day.steps() != null && fillable(log.getSteps(), log.getStepsSource()) && !Objects.equals(log.getSteps(), day.steps())) {
            log.setSteps(day.steps());
            log.setStepsSource(LogSource.MOBILE_APP);
            counts.steps++;
            changed = true;
        }
        if (hasSleep && !fillable(log.getSleepMinutes(), log.getSleepSource())
                && (day.sleepMinutes() == null || !Objects.equals(log.getSleepMinutes(), day.sleepMinutes()))) {
            counts.kept(day.date(), KeptField.SLEEP);
        }
        if (hasSleep && fillable(log.getSleepMinutes(), log.getSleepSource())) {
            Instant start = day.sleepStart() == null ? null : day.sleepStart().toInstant();
            Instant end = day.sleepEnd() == null ? null : day.sleepEnd().toInstant();
            Integer minutes = day.sleepMinutes();
            if (start != null && end != null) {
                long between = Duration.between(start, end).toMinutes();
                if (between <= 0 || between > 1440) {
                    start = null;
                    end = null;
                } else if (minutes == null) {
                    minutes = (int) between;
                }
            }
            if (minutes != null && !(Objects.equals(log.getSleepMinutes(), minutes) && Objects.equals(log.getSleepStart(), start)
                    && Objects.equals(log.getSleepEnd(), end))) {
                log.setSleepStart(start);
                log.setSleepEnd(end);
                log.setSleepMinutes(minutes);
                log.setSleepSource(LogSource.MOBILE_APP);
                counts.sleep++;
                changed = true;
            }
        }
        if (day.restingHeartRate() != null && !Objects.equals(asInt(log.getRestingHeartRate()), day.restingHeartRate())) {
            log.setRestingHeartRate(day.restingHeartRate().shortValue());
            changed = true;
        }
        if (day.activeCalories() != null && !Objects.equals(log.getActiveCalories(), day.activeCalories())) {
            log.setActiveCalories(day.activeCalories());
            changed = true;
        }
        if (changed || log.getId() == null) {
            log.setUpdatedAt(Instant.now(clock));
            dailyRepository.save(log);
        }
    }

    /** @return true when the phone's weight was stored */
    private boolean applyWeight(User member, LocalDate date, BigDecimal kg, Counts counts) {
        BigDecimal value = kg.setScale(1, java.math.RoundingMode.HALF_UP);
        WeightLog weight = weightRepository.findByMemberIdAndLogDate(member.getId(), date).orElse(null);
        if (weight != null && weight.getSource() != LogSource.MOBILE_APP && weight.getWeightKg().compareTo(value) != 0) {
            counts.kept(date, KeptField.WEIGHT);
        }
        if (weight != null && (weight.getSource() != LogSource.MOBILE_APP || weight.getWeightKg().compareTo(value) == 0)) return false;
        if (weight == null) {
            weight = WeightLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                    .logDate(date).createdAt(Instant.now(clock)).build();
        }
        weight.setWeightKg(value);
        weight.setSource(LogSource.MOBILE_APP);
        weight.setUpdatedAt(Instant.now(clock));
        weightRepository.save(weight);
        return true;
    }

    /** @return true when the session was new */
    private boolean addWorkout(User member, LocalDate date, SyncExercise e, Map<String, WorkoutType> types) {
        if (workoutRepository.existsByMemberIdAndExternalId(member.getId(), e.id())) return false;
        long minutes = Duration.between(e.start(), e.end()).toMinutes();
        if (minutes < 1) return false;
        String name = EXERCISE_TYPES.getOrDefault(e.type() == null ? "" : e.type().toUpperCase(Locale.ROOT), OTHER);
        WorkoutType type = Optional.ofNullable(types.get(name.toLowerCase(Locale.ROOT))).orElse(types.get(OTHER.toLowerCase(Locale.ROOT)));
        if (type == null) return false;
        int duration = (int) Math.min(minutes, 600);
        workoutRepository.save(WorkoutLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .logDate(date).workoutTypeId(type.getId()).durationMinutes((short) duration)
                .caloriesBurned(CalorieEngine.workoutCalories(type.getMetValue(), calorieEngine.weightOn(member.getId(), date), duration))
                .source(LogSource.MOBILE_APP).externalId(e.id()).createdAt(Instant.now(clock)).build());
        return true;
    }

    /** The phone may set a value that is empty or came from the phone before; never one the member typed. */
    private static boolean fillable(Object value, LogSource source) {
        return value == null || source == LogSource.MOBILE_APP;
    }

    private StatusDto status(User member) {
        boolean available = planFeatureGuard.has(member.getGymId(), PlanFeature.HEALTH_SYNC);
        Optional<HealthSyncDevice> device = deviceRepository.findByMemberIdAndRevokedAtIsNull(member.getId()).stream()
                .max(Comparator.comparing(HealthSyncDevice::getCreatedAt));
        return new StatusDto(available, device.isPresent(), device.map(HealthSyncDevice::getDeviceName).orElse(null),
                device.map(HealthSyncDevice::getLastSyncAt).orElse(null));
    }

    private void revokeAll(User member) {
        Instant now = Instant.now(clock);
        deviceRepository.findByMemberIdAndRevokedAtIsNull(member.getId()).forEach(d -> d.setRevokedAt(now));
        deviceRepository.flush();
    }

    private static Integer asInt(Short value) {
        return value == null ? null : value.intValue();
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class Counts {
        int applied;
        int skipped;
        int steps;
        int sleep;
        int weights;
        int workouts;
        final List<KeptManual> keptManual = new ArrayList<>();

        void kept(LocalDate date, KeptField field) {
            keptManual.add(new KeptManual(date, field));
        }
    }
}
