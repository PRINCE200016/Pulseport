package com.pulseport.branding.dto;

import jakarta.validation.constraints.Size;

/** Body of PATCH /owner/gym-page/photos/{id}; blank removes the caption. */
public record PhotoCaptionRequest(@Size(max = 80) String caption) {}
