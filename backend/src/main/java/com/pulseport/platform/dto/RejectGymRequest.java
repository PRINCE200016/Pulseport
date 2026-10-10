package com.pulseport.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of PATCH /platform/gyms/{gymId}/reject. The reason is shown to the gym owner. */
public record RejectGymRequest(
        @NotBlank(message = "Reason is required") @Size(max = 500) String reason
) {}
