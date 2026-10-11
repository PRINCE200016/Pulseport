package com.pulseport.health;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CalorieEngineTest {

    @Test
    void specExample() {
        // Spec 8.4: weight training (MET 5.0), 70 kg, 60 min -> 350 kcal
        assertThat(CalorieEngine.workoutCalories(new BigDecimal("5.0"), new BigDecimal("70"), 60)).isEqualTo(350);
    }

    @ParameterizedTest
    @CsvSource({
            "8.3, 70, 30, 291",    // running: 8.3 x 70 x 0.5 = 290.5 -> 291 (half up)
            "2.5, 55.5, 45, 104",  // yoga: 2.5 x 55.5 x 0.75 = 104.06
            "11.8, 82.4, 10, 162", // skipping: 11.8 x 82.4 / 6 = 162.05
            "4.0, 70, 1, 5"        // 4 x 70 / 60 = 4.67
    })
    void workoutCalories(String met, String weight, int minutes, int expected) {
        assertThat(CalorieEngine.workoutCalories(new BigDecimal(met), new BigDecimal(weight), minutes)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "10000, 70, 400",  // 0.04 kcal per step at 70 kg
            "10000, 85, 486",  // 400 x 85 / 70 = 485.7
            "7000, 60, 240",
            "0, 70, 0"
    })
    void stepCalories(int steps, String weight, int expected) {
        assertThat(CalorieEngine.stepCalories(steps, new BigDecimal(weight))).isEqualTo(expected);
    }

    @Test
    void dailyTotalAddsStoredWorkoutsAndSteps() {
        List<WorkoutLog> workouts = List.of(WorkoutLog.builder().caloriesBurned(350).build(),
                WorkoutLog.builder().caloriesBurned(120).build());
        assertThat(CalorieEngine.dailyTotal(10000, new BigDecimal("70"), workouts)).isEqualTo(870);
        assertThat(CalorieEngine.dailyTotal(null, new BigDecimal("70"), List.of())).isZero();
    }
}
