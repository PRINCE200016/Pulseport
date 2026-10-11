package com.pulseport.gym.dto;

import jakarta.validation.constraints.NotNull;

/** Body of PATCH /owner/branches/{id}/settings (BR-14: attendance is switched on or off per branch). */
public record BranchSettingsRequest(@NotNull(message = "attendanceEnabled is required") Boolean attendanceEnabled) {}
