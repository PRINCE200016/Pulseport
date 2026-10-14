package com.pulseport.datarights.dto;

import com.pulseport.datarights.DeletionRequestStatus;

import java.time.Instant;

/**
 * A deletion request as staff see it. After approval the member is anonymised, so fullName is the
 * placeholder and only the member code identifies the account.
 */
public record DeletionRequestDto(Long id, Long memberId, String memberCode, String fullName, Long branchId, String branchName,
                                 DeletionRequestStatus status, String reason, Instant requestedAt, Instant processedAt,
                                 String rejectionReason) {}
