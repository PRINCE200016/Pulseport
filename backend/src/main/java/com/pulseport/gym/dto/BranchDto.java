package com.pulseport.gym.dto;

import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchStatus;

import java.time.Instant;

/** A branch as seen by its Gym Owner. The QR token is not exposed; use the QR endpoints instead. */
public record BranchDto(Long id, Long gymId, String branchCode, String name, String address, String city,
                        String phone, BranchStatus status, boolean attendanceEnabled, Instant createdAt) {

    public static BranchDto from(Branch branch) {
        return new BranchDto(branch.getId(), branch.getGymId(), branch.getBranchCode(), branch.getName(),
                branch.getAddress(), branch.getCity(), branch.getPhone(), branch.getStatus(),
                Boolean.TRUE.equals(branch.getAttendanceEnabled()), branch.getCreatedAt());
    }
}
