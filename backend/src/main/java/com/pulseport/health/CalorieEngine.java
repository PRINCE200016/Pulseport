package com.pulseport.health;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Estimated calories (spec 8.4, D13: always calculated, never entered):
 * <ul>
 *   <li>workout = MET × weight_kg × (minutes / 60);</li>
 *   <li>steps = steps × 0.04 × (weight_kg / 70);</li>
 *   <li>daily total = stored workout calories + step calories.</li>
 * </ul>
 * weight_kg is the latest weight logged on or before the day, else 70 kg. Results are whole kcal,
 * rounded half up.
 */
@Component
@RequiredArgsConstructor
public class CalorieEngine {

    public static final BigDecimal DEFAULT_WEIGHT_KG = new BigDecimal("70");
    static final BigDecimal KCAL_PER_STEP_AT_70_KG = new BigDecimal("0.04");
    private static final BigDecimal SIXTY = new BigDecimal("60");
    private static final BigDecimal SEVENTY = new BigDecimal("70");

    private final WeightLogRepository weightLogRepository;

    public static int workoutCalories(BigDecimal met, BigDecimal weightKg, int minutes) {
        return met.multiply(weightKg).multiply(BigDecimal.valueOf(minutes))
                .divide(SIXTY, 0, RoundingMode.HALF_UP).intValueExact();
    }

    public static int stepCalories(Integer steps, BigDecimal weightKg) {
        if (steps == null || steps == 0) {
            return 0;
        }
        return BigDecimal.valueOf(steps).multiply(KCAL_PER_STEP_AT_70_KG).multiply(weightKg)
                .divide(SEVENTY, 0, RoundingMode.HALF_UP).intValueExact();
    }

    public static int dailyTotal(Integer steps, BigDecimal weightKg, List<WorkoutLog> workouts) {
        return stepCalories(steps, weightKg) + workouts.stream().mapToInt(WorkoutLog::getCaloriesBurned).sum();
    }

    /** The weight that applies to a member on a day. */
    public BigDecimal weightOn(Long memberId, LocalDate date) {
        return weightLogRepository.findFirstByMemberIdAndLogDateLessThanEqualOrderByLogDateDesc(memberId, date)
                .map(WeightLog::getWeightKg).orElse(DEFAULT_WEIGHT_KG);
    }
}
