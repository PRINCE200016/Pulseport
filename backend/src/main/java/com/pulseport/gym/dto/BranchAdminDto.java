package com.pulseport.gym.dto;

import com.pulseport.auth.User;
import com.pulseport.gym.Branch;

import java.time.Instant;

/** A Branch Admin as seen by the Gym Owner. Never includes the password hash. */
public record BranchAdminDto(Long id, Long gymId, String fullName, String email, String phone, Long branchId,
                             String branchCode, String branchName, String status, boolean mustChangePassword,
                             Instant lastLoginAt, Instant createdAt, String staffCode, String temporaryPassword) {

    public static BranchAdminDto from(User user, Branch branch) {
        return withPassword(user, branch, null);
    }

    /** temporaryPassword: only in the answer to create and password reset, shown once (D80). */
    public static BranchAdminDto withPassword(User user, Branch branch, String temporaryPassword) {
        return new BranchAdminDto(user.getId(), user.getGymId(), user.getFullName(), user.getEmail(), user.getPhone(),
                user.getBranchId(), branch != null ? branch.getBranchCode() : null, branch != null ? branch.getName() : null,
                user.getStatus(), Boolean.TRUE.equals(user.getMustChangePassword()), user.getLastLoginAt(), user.getCreatedAt(),
                user.getStaffCode(), temporaryPassword);
    }
}
