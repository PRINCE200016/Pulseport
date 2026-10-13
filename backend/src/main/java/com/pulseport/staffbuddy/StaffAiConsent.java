package com.pulseport.staffbuddy;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** A staff user's Staff Pulsy AI consent (V15, D38). */
@Entity
@Table(name = "staff_ai_consents")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class StaffAiConsent {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "consented_at", nullable = false, insertable = false, updatable = false)
    private Instant consentedAt;
}
