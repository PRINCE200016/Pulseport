package com.pulseport.health;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** An exercise of the platform catalogue (D91) with the body part it trains and an optional second one. */
@Entity
@Table(name = "exercises")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Exercise {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "name_hi", nullable = false, length = 80)
    private String nameHi;

    @Enumerated(EnumType.STRING)
    @Column(name = "body_part", nullable = false, length = 12)
    private BodyPart bodyPart;

    @Enumerated(EnumType.STRING)
    @Column(name = "secondary_part", length = 12)
    private BodyPart secondaryPart;

    /** Other names in lower case, separated by '|', for matching plan exercise names. */
    @Column(name = "aliases", length = 300)
    private String aliases;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean active = true;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
