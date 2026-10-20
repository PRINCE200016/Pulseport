package com.pulseport.platform.dto;

import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.PlanFeature;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/** Body of POST and PUT /platform/subscription-plans (spec 3.1, 7.3). */
public record SubscriptionPlanRequest(
        @NotBlank(message = "Name is required") @Size(max = 80) String name,
        @NotNull(message = "Billing cycle is required") BillingCycle billingCycle,
        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.00", message = "Price cannot be negative")
        @Digits(integer = 8, fraction = 2, message = "Price must have at most 8 digits and 2 decimals")
        BigDecimal price,
        @NotNull(message = "Maximum branches is required") @Min(1) @Max(1000) Integer maxBranches,
        /** Null means unlimited members. */
        @Min(1) @Max(1_000_000) Integer maxMembers,
        @NotNull(message = "AI Buddy flag is required") Boolean aiBuddyEnabled,
        @NotNull(message = "AI daily limit is required") @Min(0) @Max(1000) Integer aiDailyLimitPerMember,
        @Size(max = 200, message = "Description can be at most 200 characters") String description,
        @Size(max = 12, message = "Add at most 12 benefits")
        List<@Size(max = 80, message = "Each benefit can be at most 80 characters") String> benefits,
        /** Phase 7 features the plan includes (D48); absent keeps the current set (all for a new plan). */
        Set<PlanFeature> features
) {}
