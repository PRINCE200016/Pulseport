package com.pulseport.membership.dto;

import com.pulseport.membership.MembershipStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One membership period. {@code daysLeft} counts from today to endDate (negative once ended) and is
 * null for cancelled memberships. {@code current} is true when it covers today.
 */
public record MembershipDto(Long id, Long gymId, Long memberId, Long branchId, Long planId, String planName, LocalDate startDate,
                            LocalDate endDate, MembershipStatus status, boolean current, Long daysLeft, BigDecimal amount,
                            String notes, Long createdBy, Instant createdAt, Instant cancelledAt, String cancelReason) {}
