package com.pulseport.auth.dto;

import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.security.Role;

/**
 * The signed-in user. {@code gymName} and {@code gymLogoUrl} (M6.3) brand the app header for gym
 * users; both are null for the Platform Admin, and the logo is null when the gym has none. They are
 * filled by GET /auth/me (the login response leaves them null).
 */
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
        String uiLanguage,
        String gymName,
        String gymLogoUrl
) {
    public static UserSummaryDto from(User user) {
        return from(user, null);
    }

    public static UserSummaryDto from(User user, Gym gym) {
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
                user.getUiLanguage(),
                gym != null ? gym.getName() : null,
                gym != null ? gym.getLogoUrl() : null
        );
    }
}
