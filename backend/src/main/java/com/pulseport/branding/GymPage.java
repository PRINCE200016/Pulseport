package com.pulseport.branding;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** What a gym publishes on its welcome page (add-on W1, D41). One row per gym, created on first save. */
@Entity
@Table(name = "gym_pages")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GymPage {

    @Id
    @Column(name = "gym_id")
    private Long gymId;

    @Column(name = "tagline", length = 120)
    private String tagline;

    @Column(name = "about", length = 2000)
    private String about;

    @Column(name = "welcome_message", length = 500)
    private String welcomeMessage;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "facilities", columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private List<String> facilities = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "opening_hours", columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private List<OpeningDay> openingHours = new ArrayList<>();

    @Column(name = "whatsapp", length = 10)
    private String whatsapp;

    @Column(name = "instagram", length = 30)
    private String instagram;

    @Column(name = "website", length = 200)
    private String website;

    @Column(name = "offer_title", length = 80)
    private String offerTitle;

    @Column(name = "offer_details", length = 300)
    private String offerDetails;

    @Column(name = "offer_ends_on")
    private LocalDate offerEndsOn;

    @Column(name = "show_prices", nullable = false)
    @Builder.Default
    private boolean showPrices = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
