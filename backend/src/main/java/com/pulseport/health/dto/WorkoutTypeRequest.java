package com.pulseport.health.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Body of POST and PUT /platform/workout-types. active defaults to true when creating. */
public record WorkoutTypeRequest(
        @NotBlank(message = "Name is required") @Size(max = 60, message = "Name must be at most 60 characters") String name,
        @NotNull(message = "MET value is required")
        @DecimalMin(value = "0.1", message = "MET value must be at least 0.1")
        @DecimalMax(value = "25.0", message = "MET value must be at most 25")
        @Digits(integer = 2, fraction = 1, message = "MET value has one decimal place") BigDecimal metValue,
        Boolean active
) {}
