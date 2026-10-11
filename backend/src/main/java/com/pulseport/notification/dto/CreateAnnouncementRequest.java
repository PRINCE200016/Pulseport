package com.pulseport.notification.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * Body of POST /manage/announcements. branchId: the Gym Owner may leave it out to address every
 * branch; a Branch Admin always posts to their own branch. expiresAt defaults to 30 days from now
 * and may be at most 90 days ahead.
 */
public record CreateAnnouncementRequest(
        @NotBlank(message = "title is required") @Size(max = 120, message = "title is at most 120 characters") String title,
        @NotBlank(message = "message is required") @Size(max = 2000, message = "message is at most 2000 characters") String message,
        Long branchId,
        @Future(message = "expiresAt must be in the future") Instant expiresAt) {}
