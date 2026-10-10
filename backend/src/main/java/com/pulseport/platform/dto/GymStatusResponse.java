package com.pulseport.platform.dto;

import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;

import java.time.Instant;

/** Gym status after a hold, block or activate action. */
public record GymStatusResponse(
        Long id,
        String gymCode,
        String name,
        GymStatus status,
        Instant approvedAt,
        Instant blockedAt
) {
    public static GymStatusResponse from(Gym gym) {
        return new GymStatusResponse(gym.getId(), gym.getGymCode(), gym.getName(), gym.getStatus(),
                gym.getApprovedAt(), gym.getBlockedAt());
    }
}
