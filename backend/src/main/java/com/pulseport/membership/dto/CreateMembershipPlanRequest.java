package com.pulseport.membership.dto;

import com.pulseport.membership.AccessType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Body of POST /owner/membership-plans. SINGLE_BRANCH needs branchId (an active branch of the
 * gym); ALL_BRANCHES must not have one (BR-10).
 */
public record CreateMembershipPlanRequest(
        @NotBlank(message = "Name is required") @Size(max = 80) String name,
        @NotNull(message = "Access type is required") AccessType accessType,
        Long branchId,
        @NotNull(message = "Duration is required")
        @Min(value = 1, message = "Duration must be at least 1 day")
        @Max(value = 3660, message = "Duration must be at most 3660 days") Integer durationDays,
        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.00", message = "Price cannot be negative")
        @Digits(integer = 8, fraction = 2, message = "Price must have at most 8 digits and 2 decimals") BigDecimal price,
        @Size(max = 200, message = "Description can be at most 200 characters") String description,
        @Size(max = 12, message = "Add at most 12 benefits")
        List<@Size(max = 80, message = "Each benefit can be at most 80 characters") String> benefits
) {}
