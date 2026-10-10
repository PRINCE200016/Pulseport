package com.pulseport.platform.dto;

import jakarta.validation.constraints.NotNull;

/** Body of PATCH /platform/subscription-plans/{id}/status. Inactive plans cannot be assigned. */
public record PlanStatusRequest(@NotNull(message = "Active flag is required") Boolean active) {}
