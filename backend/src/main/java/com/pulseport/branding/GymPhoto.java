package com.pulseport.branding;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.Instant;

/** A welcome-page photo in one of six slots; the slot is also its fixed public id in image storage. */
@Entity
@Table(name = "gym_photos")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GymPhoto {

    public static final int MAX_PHOTOS = 6;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "slot", nullable = false)
    private short slot;

    @Column(name = "url", nullable = false, length = 500)
    private String url;

    @Column(name = "caption", length = 80)
    private String caption;

    @Column(name = "position", nullable = false)
    private short position;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
