package com.pulseport.buddy.dto;

import com.pulseport.buddy.BuddyTemplateCategory;
import com.pulseport.member.BuddyLanguage;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of POST and PUT /platform/buddy-templates. conditionKey defaults to ANY and must be one the
 * category understands; messageText may use only the known placeholders. active defaults to true.
 */
public record BuddyTemplateRequest(
        @NotNull(message = "Category is required") BuddyTemplateCategory category,
        @NotNull(message = "Language is required") BuddyLanguage language,
        @Size(max = 40, message = "Condition must be at most 40 characters") String conditionKey,
        @NotBlank(message = "Message is required") @Size(max = 500, message = "Message must be at most 500 characters") String messageText,
        Boolean active
) {}
