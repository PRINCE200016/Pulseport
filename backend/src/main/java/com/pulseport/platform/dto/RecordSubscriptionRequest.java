package com.pulseport.platform.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Body of POST /platform/gyms/{gymId}/subscriptions: a renewal or plan change paid offline.
 * When startDate is omitted it is derived from the gym's current coverage (D11).
 */
public record RecordSubscriptionRequest(
        @NotNull(message = "Plan is required") Long planId,
        LocalDate startDate,
        @NotNull(message = "Amount paid is required")
        @DecimalMin(value = "0.00", message = "Amount cannot be negative")
        @Digits(integer = 8, fraction = 2, message = "Amount must have at most 8 digits and 2 decimals")
        BigDecimal amountPaid,
        @Size(max = 500) String paymentNote
) {}
