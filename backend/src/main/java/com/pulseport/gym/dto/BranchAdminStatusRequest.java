package com.pulseport.gym.dto;

import jakarta.validation.constraints.NotNull;

/** Body of PATCH /owner/branch-admins/{id}/status. */
public record BranchAdminStatusRequest(@NotNull(message = "Status is required") Status status) {

    /** A Branch Admin is either enabled or disabled; PENDING and REJECTED apply to self-registered users only. */
    public enum Status { ACTIVE, INACTIVE }
}
