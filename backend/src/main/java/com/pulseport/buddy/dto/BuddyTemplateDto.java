package com.pulseport.buddy.dto;

import com.pulseport.buddy.BuddyMessageTemplate;
import com.pulseport.buddy.BuddyTemplateCategory;
import com.pulseport.member.BuddyLanguage;

import java.time.Instant;

/** A Buddy template as the Platform Admin sees it. */
public record BuddyTemplateDto(Long id, BuddyTemplateCategory category, BuddyLanguage language, String conditionKey,
                               String messageText, boolean active, Instant createdAt, Instant updatedAt) {

    public static BuddyTemplateDto from(BuddyMessageTemplate t) {
        return new BuddyTemplateDto(t.getId(), t.getCategory(), t.getLanguage(), t.getConditionKey(), t.getMessageText(),
                Boolean.TRUE.equals(t.getActive()), t.getCreatedAt(), t.getUpdatedAt());
    }
}
