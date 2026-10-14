package com.pulseport.datarights.dto;

import com.pulseport.datarights.AccountDeletionRequest;
import com.pulseport.datarights.DeletionRequestStatus;

import java.time.Instant;

/** The member's own deletion request and its outcome. */
public record MyDeletionRequestDto(Long id, DeletionRequestStatus status, String reason, Instant requestedAt,
                                   Instant processedAt, String rejectionReason) {

    public static MyDeletionRequestDto from(AccountDeletionRequest r) {
        return new MyDeletionRequestDto(r.getId(), r.getStatus(), r.getReason(), r.getRequestedAt(), r.getProcessedAt(),
                r.getRejectionReason());
    }
}
