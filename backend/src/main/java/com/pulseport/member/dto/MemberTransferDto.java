package com.pulseport.member.dto;

import java.time.Instant;

/** A row of the transfer history (GET /owner/transfers). Names are null if the row no longer exists. */
public record MemberTransferDto(Long id, Long gymId, Long memberId, String memberCode, String memberName,
                                Long fromBranchId, String fromBranchName, Long toBranchId, String toBranchName,
                                String reason, Long transferredBy, String transferredByName, Instant transferredAt) {}
