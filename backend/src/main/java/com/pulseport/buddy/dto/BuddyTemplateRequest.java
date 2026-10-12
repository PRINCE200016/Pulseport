package com.pulseport.buddy.dto;

import com.pulseport.buddy.BuddyCategory;
import com.pulseport.buddy.BuddyCondition;
import com.pulseport.member.BuddyLanguage;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of POST and PUT /platform/buddy-templates. conditionKey defaults to ANY; active defaults to
 * true when creating and stays unchanged when omitted on update. messageText may use only the
 * placeholders {buddy_name}, {streak}, {days} and {steps}.
 */
public record BuddyTemplateRequest(
        @NotNull(message = "Category is required") BuddyCategory category,
        @NotNull(message = "Language is required") BuddyLanguage language,
        BuddyCondition conditionKey,
        @NotBlank(message = "Message text is required")
        @Size(max = 500, message = "Message text must be at most 500 characters") String messageText,
        Boolean active
) {}
