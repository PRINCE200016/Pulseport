package com.pulseport.auth.dto;

import com.pulseport.auth.User;
import com.pulseport.security.Role;

public record UserSummaryDto(
        Long id,
        String userCode,
        String fullName,
        String email,
        String phone,
        Role role,
        Long gymId,
        Long branchId,
        String status,
        String uiLanguage
) {
    public static UserSummaryDto from(User user) {
        return new UserSummaryDto(
                user.getId(),
                user.getUserCode(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole(),
                user.getGymId(),
                user.getBranchId(),
                user.getStatus(),
                user.getUiLanguage()
        );
    }
}
