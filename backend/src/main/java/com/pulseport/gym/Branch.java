package com.pulseport.gym;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.Filter;

@Entity
@Table(name = "branches")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Branch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "branch_code", unique = true, length = 16)
    private String branchCode;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "address", length = 255)
    private String address;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "phone", length = 20)
    private String phone;

    /** Exact location for directions (D52); both set or both null. */
    @Column(name = "latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    /** A Google Maps link the owner pasted (D52). */
    @Column(name = "map_url", length = 500)
    private String mapUrl;

    /** Punch-in only within geofenceRadiusM of the coordinates (D69); needs coordinates. */
    @Column(name = "geofence_enabled", nullable = false)
    @Builder.Default
    private Boolean geofenceEnabled = false;

    @Column(name = "geofence_radius_m", nullable = false)
    @Builder.Default
    private Integer geofenceRadiusM = 200;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    @Builder.Default
    private BranchStatus status = BranchStatus.ACTIVE;

    @Column(name = "member_qr_token", nullable = false, unique = true, length = 64)
    private String memberQrToken;

    /** Fixed token of the check-in QR members scan to record a visit (M7.3); separate from the join QR. */
    @Column(name = "checkin_token", nullable = false, unique = true, length = 64)
    @Builder.Default
    private String checkinToken = MemberQrTokens.newToken();

    @Column(name = "attendance_enabled", nullable = false)
    @Builder.Default
    private Boolean attendanceEnabled = false;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
