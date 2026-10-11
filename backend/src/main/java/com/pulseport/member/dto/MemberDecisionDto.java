package com.pulseport.member.dto;

import com.pulseport.membership.MembershipStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Result of approving or rejecting a member. memberCode and membership are null for a rejection.
 */
public record MemberDecisionDto(Long memberId, Long gymId, Long branchId, String fullName, String status,
                                String memberCode, String rejectionReason, Membership membership) {

    public record Membership(Long id, Long planId, String planName, LocalDate startDate, LocalDate endDate,
                             MembershipStatus status, BigDecimal amount) {}
}
