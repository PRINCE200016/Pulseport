package com.pulseport.member.dto;

import com.pulseport.membership.MembershipState;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A row of the staff member list. membershipState, currentPlanName, paidUntil and daysLeft describe
 * coverage today; currentPlanName and daysLeft are null when no membership covers today.
 */
public record MemberListItemDto(Long id, String memberCode, String fullName, String email, String phone, Long branchId,
                                String branchName, String status, MembershipState membershipState, String currentPlanName,
                                LocalDate paidUntil, Long daysLeft, Instant approvedAt, Instant createdAt) {}
