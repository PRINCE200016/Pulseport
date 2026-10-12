package com.pulseport.buddy.dto;

import com.pulseport.buddy.BuddyCategory;
import com.pulseport.buddy.BuddyCondition;
import com.pulseport.buddy.BuddyMessageTemplate;
import com.pulseport.member.BuddyLanguage;

import java.time.Instant;

public record BuddyTemplateDto(Long id, BuddyCategory category, BuddyLanguage language, BuddyCondition conditionKey,
                               String messageText, boolean active, Instant createdAt, Instant updatedAt) {

    public static BuddyTemplateDto from(BuddyMessageTemplate t) {
        return new BuddyTemplateDto(t.getId(), t.getCategory(), t.getLanguage(), t.getConditionKey(), t.getMessageText(),
                Boolean.TRUE.equals(t.getActive()), t.getCreatedAt(), t.getUpdatedAt());
    }
}
