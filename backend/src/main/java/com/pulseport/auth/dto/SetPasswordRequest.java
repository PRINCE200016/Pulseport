package com.pulseport.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /auth/set-password: the token from the emailed link and the chosen password. */
public record SetPasswordRequest(
        @NotBlank(message = "Token is required") @Size(max = 128) String token,
        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be 8 to 72 characters") String password
) {}
