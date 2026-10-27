package com.pulseport.gym.dto;

import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchStatus;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A branch as seen by its Gym Owner. The QR token is not exposed; use the QR endpoints instead.
 * latitude, longitude and mapUrl are the location for directions (D52), null until the owner sets it.
 * geofenceEnabled: members may punch in only within geofenceRadiusM metres of it (D69).
 */
public record BranchDto(Long id, Long gymId, String branchCode, String name, String address, String city,
                        String phone, BranchStatus status, boolean attendanceEnabled, Instant createdAt,
                        BigDecimal latitude, BigDecimal longitude, String mapUrl, boolean geofenceEnabled,
                        int geofenceRadiusM) {

    public static BranchDto from(Branch branch) {
        return new BranchDto(branch.getId(), branch.getGymId(), branch.getBranchCode(), branch.getName(),
                branch.getAddress(), branch.getCity(), branch.getPhone(), branch.getStatus(),
                Boolean.TRUE.equals(branch.getAttendanceEnabled()), branch.getCreatedAt(),
                branch.getLatitude(), branch.getLongitude(), branch.getMapUrl(),
                Boolean.TRUE.equals(branch.getGeofenceEnabled()), branch.getGeofenceRadiusM());
    }
}
