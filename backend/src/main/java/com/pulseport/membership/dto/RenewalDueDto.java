package com.pulseport.membership.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/** A member whose paid-up coverage ends within the requested window and who has not renewed. */
// Distinct schema name: the platform has its own RenewalDueDto (gyms), and OpenAPI merges equal names
@Schema(name = "MemberRenewalDueDto")
public record RenewalDueDto(Long memberId, String memberCode, String fullName, String phone, Long branchId,
                            String branchName, Long membershipId, String planName, LocalDate endDate, long daysLeft) {}
