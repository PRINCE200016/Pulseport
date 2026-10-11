package com.pulseport.notification.dto;

import com.pulseport.notification.Notification;
import com.pulseport.notification.NotificationType;

import java.time.Instant;

public record NotificationDto(Long id, NotificationType type, String title, String message, boolean read, Instant createdAt,
                              Instant readAt) {

    public static NotificationDto from(Notification n) {
        return new NotificationDto(n.getId(), n.getType(), n.getTitle(), n.getMessage(), Boolean.TRUE.equals(n.getRead()),
                n.getCreatedAt(), n.getReadAt());
    }
}
