package com.pulseport.membership.dto;

import jakarta.validation.constraints.NotNull;

/** Body of PATCH /owner/membership-plans/{id}/status. Inactive plans cannot be assigned to members. */
public record MembershipPlanStatusRequest(@NotNull(message = "Active flag is required") Boolean active) {}
