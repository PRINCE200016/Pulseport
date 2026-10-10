package com.pulseport.platform.dto;

import com.pulseport.gym.GymStatus;

import java.time.Instant;
import java.time.LocalDate;

/** Row of the Platform Admin gym list. Plan and paidUntil are null for gyms without a subscription. */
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
        Instant approvedAt
) {}
