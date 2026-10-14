package com.pulseport.platform.dto;

import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;

import java.time.Instant;

/**
 * Gym status after scheduling or cancelling a deletion. {@code deletionDueAt} is when the daily job
 * will delete the data (scheduled time + deletion_retention_days); null when nothing is scheduled.
 */
public record GymDeletionStatusDto(Long id, String gymCode, String name, GymStatus status, Instant deletionScheduledAt,
                                   Instant deletionDueAt) {

    public static GymDeletionStatusDto from(Gym gym, Instant dueAt) {
        return new GymDeletionStatusDto(gym.getId(), gym.getGymCode(), gym.getName(), gym.getStatus(),
                gym.getDeletionScheduledAt(), dueAt);
    }
}
