package com.pulseport.buddy;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.LocalDate;

/** Per-member daily AI usage (spec 7.x ai_usage_daily). Written only through the atomic upserts of the repository. */
@Entity
@Table(name = "ai_usage_daily")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@NoArgsConstructor
public class AiUsageDaily {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "usage_date", nullable = false)
    private LocalDate usageDate;

    @Column(name = "request_count", nullable = false)
    private Integer requestCount;

    @Column(name = "tokens_used", nullable = false)
    private Integer tokensUsed;
}
