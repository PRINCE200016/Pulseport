package com.pulseport.gym.dto;

import com.pulseport.gym.BranchStatus;
import jakarta.validation.constraints.NotNull;

/** Body of PATCH /owner/branches/{id}/status. */
public record BranchStatusRequest(@NotNull(message = "Status is required") BranchStatus status) {}
