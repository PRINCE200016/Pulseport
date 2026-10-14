package com.pulseport.datarights.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of PATCH /manage/delete-requests/{id}/reject. The member sees the reason. */
public record RejectDeletionRequest(
        @NotBlank(message = "Reason is required") @Size(max = 500, message = "Reason must be at most 500 characters") String reason
) {}
