package com.pulseport.platform.dto;

import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;

import java.time.Instant;
import java.util.Map;

/** Result of an immediate hard delete: the gym tombstone and the rows removed per table. */
public record GymDeletedDto(Long id, String gymCode, String name, GymStatus status, Instant deletedAt, Instant purgedAt,
                            Map<String, Integer> rowsDeleted) {

    public static GymDeletedDto from(Gym gym, Map<String, Integer> rowsDeleted) {
        return new GymDeletedDto(gym.getId(), gym.getGymCode(), gym.getName(), gym.getStatus(), gym.getDeletedAt(),
                gym.getPurgedAt(), rowsDeleted);
    }
}
