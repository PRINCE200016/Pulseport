package com.pulseport.health.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** An exercise of a logged session (D91): a catalogue id; sets, reps and weight are optional. */
public record ExerciseLogRequest(
        @NotNull(message = "Choose an exercise") Long exerciseId,
        @Min(value = 1, message = "1 to 20 sets") @Max(value = 20, message = "1 to 20 sets") Integer sets,
        @Min(value = 1, message = "1 to 100 reps") @Max(value = 100, message = "1 to 100 reps") Integer reps,
        @DecimalMin(value = "0.0", message = "0 to 500 kg") @DecimalMax(value = "500.0", message = "0 to 500 kg")
        @Digits(integer = 3, fraction = 1, message = "Weight in steps of 0.1 kg") BigDecimal weightKg
) {}
