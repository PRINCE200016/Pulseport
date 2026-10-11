package com.pulseport.notification;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * An in-app notification for one user. Always read by the recipient's own user id; (user_id,
 * ref_key) is unique so a notification, and its email, happens at most once.
 */
@Entity
@Table(name = "notifications")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Notification {

    /** IN_APP, or BOTH when an email was sent as well. */
    public enum Channel { IN_APP, EMAIL, BOTH }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id")
    private Long gymId;

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private NotificationType type;

    @Column(name = "title", nullable = false, length = 120)
    private String title;

    @Column(name = "message", nullable = false)
    private String message;

    @Column(name = "ref_key", nullable = false, length = 100)
    private String refKey;

    @Column(name = "is_read", nullable = false)
    @Builder.Default
    private Boolean read = false;

    @Column(name = "read_at")
    private Instant readAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "sent_via", nullable = false, length = 8)
    @Builder.Default
    private Channel sentVia = Channel.IN_APP;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
