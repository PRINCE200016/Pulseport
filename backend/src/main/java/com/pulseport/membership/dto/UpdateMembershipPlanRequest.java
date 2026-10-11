package com.pulseport.membership.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Body of PUT /owner/membership-plans/{id}. Access type and branch are fixed once created, because
 * existing memberships were sold under them; create a new plan to change access.
 */
public record UpdateMembershipPlanRequest(
        @NotBlank(message = "Name is required") @Size(max = 80) String name,
        @NotNull(message = "Duration is required")
        @Min(value = 1, message = "Duration must be at least 1 day")
        @Max(value = 3660, message = "Duration must be at most 3660 days") Integer durationDays,
        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.00", message = "Price cannot be negative")
        @Digits(integer = 8, fraction = 2, message = "Price must have at most 8 digits and 2 decimals") BigDecimal price
) {}
