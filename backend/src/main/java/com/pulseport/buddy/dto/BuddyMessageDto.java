package com.pulseport.buddy.dto;

import com.pulseport.buddy.AiMessage;

import java.time.Instant;

/** One chat history entry; sender MEMBER or BUDDY. */
public record BuddyMessageDto(Long id, AiMessage.Sender sender, String content, Instant createdAt) {

    public static BuddyMessageDto from(AiMessage m) {
        return new BuddyMessageDto(m.getId(), m.getSender(), m.getContent(), m.getCreatedAt());
    }
}
