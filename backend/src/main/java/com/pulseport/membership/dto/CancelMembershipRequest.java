package com.pulseport.membership.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of PATCH /manage/memberships/{id}/cancel. */
public record CancelMembershipRequest(
        @NotBlank(message = "Reason is required") @Size(max = 500, message = "Reason must be at most 500 characters") String reason
) {}
