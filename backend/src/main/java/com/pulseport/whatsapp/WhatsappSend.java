package com.pulseport.whatsapp;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.Instant;

/** A staff member opened WhatsApp for one member or enquiry on one occasion (M7.11). */
@Entity
@Table(name = "whatsapp_sends")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WhatsappSend {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "branch_id")
    private Long branchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20)
    private WhatsappKind kind;

    /** A member's user id, or an enquiry id for FOLLOW_UP */
    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "ref_key", nullable = false, length = 40)
    private String refKey;

    @Column(name = "sent_by")
    private Long sentBy;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;
}
