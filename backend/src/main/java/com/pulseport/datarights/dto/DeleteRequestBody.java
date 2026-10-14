package com.pulseport.datarights.dto;

import jakarta.validation.constraints.Size;

/** Body of POST /me/delete-request; the reason is optional and shown to the gym staff. */
public record DeleteRequestBody(@Size(max = 500, message = "Reason must be at most 500 characters") String reason) {}
