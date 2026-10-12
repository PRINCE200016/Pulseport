package com.pulseport.notification.dto;

import com.pulseport.notification.Announcement;

import java.time.Instant;

/** An announcement. branchId null = all branches of the gym; active = not expired yet. */
public record AnnouncementDto(Long id, Long gymId, Long branchId, String title, String message, Long createdBy, Instant createdAt,
                              Instant expiresAt, boolean active) {

    public static AnnouncementDto from(Announcement a, Instant now) {
        return new AnnouncementDto(a.getId(), a.getGymId(), a.getBranchId(), a.getTitle(), a.getMessage(), a.getCreatedBy(), a.getCreatedAt(),
                a.getExpiresAt(), a.getExpiresAt().isAfter(now));
    }
}
