package com.pulseport.push;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * A device that receives push notifications for a user (D85): a browser (WEB: the push endpoint URL
 * and its keys) or the Android app (FCM: the registration token). No gym_id: it goes with its user.
 */
@Entity
@Table(name = "push_subscriptions")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PushSubscription {

    public enum Kind { WEB, FCM }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 5)
    private Kind kind;

    @Column(name = "token", nullable = false, length = 1000)
    private String token;

    @Column(name = "p256dh", length = 200)
    private String p256dh;

    @Column(name = "auth", length = 100)
    private String auth;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "last_seen_at", nullable = false)
    @Builder.Default
    private Instant lastSeenAt = Instant.now();
}
