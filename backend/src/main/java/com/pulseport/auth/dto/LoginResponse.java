package com.pulseport.auth.dto;

public record LoginResponse(
        String accessToken,
        UserSummaryDto user,
        boolean mustChangePassword
) {
}
