package com.pulseport.attendance.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Member self check-in and the at-risk list (M7.3). */
public final class SelfCheckInDtos {

    private SelfCheckInDtos() {}

    /** POST /me/check-in: the token from the branch check-in QR. */
    @Schema(name = "SelfCheckInRequest")
    public record Request(@NotBlank(message = "Check-in code is required") @Size(max = 64) String token) {}

    /** alreadyCheckedIn: the member had already checked in at this branch today; the earlier visit is returned. */
    @Schema(name = "SelfCheckInDto")
    public record Result(boolean alreadyCheckedIn, String gymName, String branchName, Instant checkInAt) {}

    @Schema(name = "AtRiskMemberDto")
    public record AtRiskMember(Long memberId, String memberCode, String fullName, String phone, Long branchId, String branchName,
                               Instant lastVisit, long daysSinceLastVisit, long recentVisits) {}
}
