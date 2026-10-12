package com.pulseport.buddy.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /me/buddy/chat. AI_MAX_MESSAGE_CHARS may set a lower limit than 1000. */
public record BuddyChatRequest(
        @NotBlank(message = "Message is required") @Size(max = 1000, message = "Message must be at most 1000 characters") String message
) {}
