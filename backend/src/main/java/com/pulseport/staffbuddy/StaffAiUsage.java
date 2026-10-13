package com.pulseport.staffbuddy;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

/** Successful Staff Pulsy AI replies per user and day (V15). Written only through the repository's upserts. */
@Entity
@Table(name = "staff_ai_usage_daily")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class StaffAiUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "gym_id")
    private Long gymId;

    @Column(name = "usage_date", nullable = false)
    private LocalDate usageDate;

    @Column(name = "request_count", nullable = false)
    private int requestCount;

    @Column(name = "tokens_used", nullable = false)
    private int tokensUsed;
}
