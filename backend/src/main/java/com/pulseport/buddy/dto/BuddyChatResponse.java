package com.pulseport.buddy.dto;

/**
 * Answer of POST /me/buddy/chat (spec 9.9). type TEXT: a plain reply; LOG_PROPOSAL: reply plus a
 * validated proposal to confirm; FALLBACK: the AI was unavailable and reply is a template (the UI
 * offers the quick log; the message did not count towards the daily limit).
 */
public record BuddyChatResponse(String type, String reply, BuddyProposalDto proposal, BuddyUsageDto usage) {}
