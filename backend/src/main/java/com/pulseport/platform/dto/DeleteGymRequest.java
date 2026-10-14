package com.pulseport.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of DELETE /platform/gyms/{gymId}: the gym's exact name, typed to confirm (spec 4.9). */
public record DeleteGymRequest(
        @NotBlank(message = "Type the gym's name to confirm") @Size(max = 120) String confirmName
) {}
