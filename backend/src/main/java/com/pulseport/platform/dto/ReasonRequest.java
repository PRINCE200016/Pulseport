package com.pulseport.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of PATCH /platform/gyms/{gymId}/reject, /hold and /block. The reason is shown to the gym owner. */
public record ReasonRequest(
        @NotBlank(message = "Reason is required") @Size(max = 500) String reason
) {}
