package com.pulseport.gym.dto;

import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;

import java.time.Instant;

/**
 * The Gym Owner's view of their gym. {@code email} and {@code phone} are the gym's contact details;
 * the owner's sign-in email is part of their user account and is not changed here.
 */
public record GymProfileDto(Long id, String gymCode, String name, String ownerName, String email, String phone,
                            String address, String city, String state, String timezone, GymStatus status,
                            Instant approvedAt, Instant createdAt, String logoUrl) {

    public static GymProfileDto from(Gym gym) {
        return new GymProfileDto(gym.getId(), gym.getGymCode(), gym.getName(), gym.getOwnerName(), gym.getEmail(),
                gym.getPhone(), gym.getAddress(), gym.getCity(), gym.getState(), gym.getTimezone(), gym.getStatus(),
                gym.getApprovedAt(), gym.getCreatedAt(), gym.getLogoUrl());
    }
}
