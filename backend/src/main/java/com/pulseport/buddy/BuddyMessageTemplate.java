package com.pulseport.buddy;

import com.pulseport.member.BuddyLanguage;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** A pre-written Buddy message (spec 7.7), platform-level master data; used without AI calls. */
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
    private BuddyTemplateCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "language", nullable = false, length = 12)
    private BuddyLanguage language;

    @Column(name = "condition_key", nullable = false, length = 40)
    private String conditionKey;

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
