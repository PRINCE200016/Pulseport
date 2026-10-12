package com.pulseport.buddy.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Reply of POST /me/buddy/chat (spec 9.9). type TEXT or LOG_PROPOSAL; a proposal is never saved by
 * the server: the member confirms it through PUT /me/logs/daily/{date} and POST /me/workouts.
 * fallback is true when the AI was unavailable and the reply is a fixed template (the app then shows
 * the quick log form). remainingToday is the member's AI messages left today.
 */
public record BuddyChatResponse(String type, String reply, BuddyLogProposal proposal, boolean fallback, int remainingToday) {

    public static final String TEXT = "TEXT";
    public static final String LOG_PROPOSAL = "LOG_PROPOSAL";

    /** Values already checked against the log endpoints' ranges; null fields are not part of the proposal. */
    public record BuddyLogProposal(LocalDate date, Integer steps, Integer sleepMinutes, Integer waterGlasses,
                           List<BuddyProposedWorkout> workouts) {}

    public record BuddyProposedWorkout(Long workoutTypeId, String name, int minutes) {}
}
