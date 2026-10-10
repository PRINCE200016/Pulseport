package com.pulseport.platform.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Body of PATCH /platform/gyms/{gymId}/approve. Payment fields record the offline payment, if any. */
public record ApproveGymRequest(
        @NotNull(message = "Plan is required") Long planId,
        @NotNull(message = "Start date is required") LocalDate startDate,
        @DecimalMin(value = "0.00", message = "Amount cannot be negative")
        @Digits(integer = 8, fraction = 2, message = "Amount must have at most 8 digits and 2 decimals")
        BigDecimal amountPaid,
        @Size(max = 500) String paymentNote
) {}
