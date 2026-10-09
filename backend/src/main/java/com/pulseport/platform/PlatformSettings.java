package com.pulseport.platform;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "platform_settings")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlatformSettings {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_registration_token", nullable = false, unique = true, length = 64)
    private String gymRegistrationToken;

    @Column(name = "grace_period_days", nullable = false)
    @Builder.Default
    private Integer gracePeriodDays = 7;

    @Column(name = "deletion_retention_days", nullable = false)
    @Builder.Default
    private Integer deletionRetentionDays = 90;

    @Column(name = "chat_retention_days", nullable = false)
    @Builder.Default
    private Integer chatRetentionDays = 30;

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
