package com.pulseport.whatsapp;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.Instant;

/** A gym's own wording for one reminder list in one language (M7.11); without a row the default applies. */
@Entity
@Table(name = "whatsapp_templates")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WhatsappTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20)
    private WhatsappKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "language", nullable = false, length = 10)
    private TemplateLanguage language;

    @Column(name = "body", nullable = false, length = 600)
    private String body;

    @Column(name = "updated_by")
    private Long updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
