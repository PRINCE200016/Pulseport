package com.pulseport.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of PATCH /manage/approvals/{memberId}/reject. The member sees the reason at login. */
public record RejectMemberRequest(
        @NotBlank(message = "Reason is required") @Size(max = 500, message = "Reason must be at most 500 characters") String reason
) {}
