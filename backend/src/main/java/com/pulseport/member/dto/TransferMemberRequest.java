package com.pulseport.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of POST /owner/members/{id}/transfer (spec 4.7). */
public record TransferMemberRequest(
        @NotNull(message = "Destination branch is required") Long toBranchId,
        @NotBlank(message = "Reason is required") @Size(max = 500, message = "Reason must be at most 500 characters") String reason
) {}
