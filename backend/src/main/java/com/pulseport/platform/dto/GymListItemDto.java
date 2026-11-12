package com.pulseport.platform.dto;

import com.pulseport.gym.GymStatus;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Row of the Platform Admin gym list. Plan and paidUntil are null for gyms without a subscription.
 * D96: branchCount (all branches), activeMembers and totalMembers (PENDING, ACTIVE and INACTIVE
 * members; counts only, never member details) and subscriptionStatus: ACTIVE (covered today),
 * UPCOMING (only a future subscription) or NONE.
 */
public record GymListItemDto(
        Long id,
        String gymCode,
        String name,
        String ownerName,
        String email,
        String phone,
        String city,
        String state,
        GymStatus status,
        String currentPlanName,
        LocalDate paidUntil,
        Instant createdAt,
        Instant approvedAt,
        long branchCount,
        long activeMembers,
        long totalMembers,
        String subscriptionStatus
) {}
