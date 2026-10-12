package com.pulseport.buddy.dto;

import java.util.List;

/**
 * A page of chat history, oldest first. nextBefore is the cursor for the older page
 * (GET /me/buddy/messages?before=nextBefore), or null when there is nothing older.
 */
public record BuddyMessagesDto(List<BuddyMessageDto> items, Long nextBefore) {}
