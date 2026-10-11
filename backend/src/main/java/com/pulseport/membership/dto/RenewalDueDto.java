package com.pulseport.membership.dto;

import java.time.LocalDate;

/** A member whose paid-up coverage ends within the requested window and who has not renewed. */
public record RenewalDueDto(Long memberId, String memberCode, String fullName, String phone, Long branchId,
                            String branchName, Long membershipId, String planName, LocalDate endDate, long daysLeft) {}
