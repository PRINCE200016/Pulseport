package com.pulseport.health;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.Instant;

/** A badge a member has earned (spec 7.x, Appendix B); at most one per member and code. Gym filter only (D4). */
@Entity
@Table(name = "member_badges")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@NoArgsConstructor
public class MemberBadge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "badge_code", nullable = false, length = 30)
    private BadgeCode badgeCode;

    @Column(name = "earned_at", nullable = false)
    private Instant earnedAt;
}
