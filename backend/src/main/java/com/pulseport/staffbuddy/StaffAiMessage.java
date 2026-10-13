package com.pulseport.staffbuddy;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * One Staff Pulsy chat message (V15, D38). Owned by the staff user: the Platform Admin has no gym, so
 * there is no tenant filter and every query goes by user id from the JWT.
 */
@Entity
@Table(name = "staff_ai_messages")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffAiMessage {

    public enum Sender { STAFF, BUDDY }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "gym_id")
    private Long gymId;

    @Enumerated(EnumType.STRING)
    @Column(name = "sender", nullable = false, length = 8)
    private Sender sender;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
