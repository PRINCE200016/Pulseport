package com.pulseport.health.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Body of POST /me/weights: one weight per day; a second entry for the same day replaces it. */
public record WeightRequest(
        @NotNull(message = "Date is required") LocalDate date,
        @NotNull(message = "Weight is required")
        @DecimalMin(value = "20.0", message = "Weight must be at least 20 kg")
        @DecimalMax(value = "300.0", message = "Weight must be at most 300 kg")
        @Digits(integer = 3, fraction = 1, message = "Weight has one decimal place") BigDecimal weightKg
) {}
