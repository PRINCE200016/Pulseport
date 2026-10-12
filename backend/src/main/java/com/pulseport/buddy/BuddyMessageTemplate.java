package com.pulseport.buddy;

import com.pulseport.member.BuddyLanguage;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** A pre-written Buddy message used without AI calls (spec 7.x); platform-wide, not tenant-owned. */
@Entity
@Table(name = "buddy_message_templates")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BuddyMessageTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private BuddyCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "language", nullable = false, length = 12)
    private BuddyLanguage language;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition_key", nullable = false, length = 40)
    @Builder.Default
    private BuddyCondition conditionKey = BuddyCondition.ANY;

    @Column(name = "message_text", nullable = false)
    private String messageText;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean active = true;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt;
}
