package com.pulseport.buddy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseport.buddy.dto.BuddyChatResponse;
import com.pulseport.buddy.dto.BuddyChatResponse.BuddyLogProposal;
import com.pulseport.buddy.dto.BuddyChatResponse.BuddyProposedWorkout;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reads the model's JSON reply (spec 9.9, 10.4) and checks a log proposal with the same limits as the
 * log endpoints (DailyLogRequest, WorkoutRequest) and the D18 edit window. Any invalid value drops the
 * whole proposal; the server never saves it either way.
 */
final class BuddyReplyParser {

    static final int MAX_REPLY_CHARS = 1000;
    static final int MAX_WORKOUTS = 5;
    private static final ObjectMapper JSON = new ObjectMapper();

    /** @param proposalRejected the model proposed values that failed the checks */
    record Parsed(String type, String reply, BuddyLogProposal proposal, boolean proposalRejected) {}

    private BuddyReplyParser() {}

    /** @return null when the text is not a usable reply (the caller then answers with the fallback) */
    static Parsed parse(String text, LocalDate today, Map<Long, String> workoutTypes) {
        JsonNode root;
        try {
            root = JSON.readTree(strip(text));
        } catch (IOException e) {
            return null;
        }
        if (root == null || !root.isObject() || !root.path("reply").isTextual() || root.path("reply").asText().isBlank()) {
            return null;
        }
        String reply = root.path("reply").asText().strip();
        if (reply.length() > MAX_REPLY_CHARS) {
            reply = reply.substring(0, MAX_REPLY_CHARS);
        }
        if (!BuddyChatResponse.LOG_PROPOSAL.equals(root.path("type").asText()) || !root.path("proposal").isObject()) {
            return new Parsed(BuddyChatResponse.TEXT, reply, null, false);
        }
        BuddyLogProposal proposal = proposal(root.path("proposal"), today, workoutTypes);
        return proposal == null ? new Parsed(BuddyChatResponse.TEXT, reply, null, true)
                : new Parsed(BuddyChatResponse.LOG_PROPOSAL, reply, proposal, false);
    }

    /** Removes a ```json fence some models add despite the JSON response type. */
    private static String strip(String text) {
        String t = text == null ? "" : text.strip();
        if (t.startsWith("```")) {
            t = t.replaceFirst("^```[a-zA-Z]*", "").replaceFirst("```$", "").strip();
        }
        return t;
    }

    private static BuddyLogProposal proposal(JsonNode p, LocalDate today, Map<Long, String> workoutTypes) {
        LocalDate date = today;
        if (p.hasNonNull("date")) {
            try {
                date = LocalDate.parse(p.get("date").asText());
            } catch (DateTimeParseException e) {
                return null;
            }
            if (date.isAfter(today) || date.isBefore(today.minusDays(6))) {
                return null;
            }
        }
        Integer steps;
        Integer sleep;
        Integer water;
        try {
            steps = intIn(p.get("steps"), 0, 100000);
            sleep = intIn(p.get("sleepMinutes"), 0, 1440);
            water = intIn(p.get("waterGlasses"), 0, 30);
        } catch (IllegalArgumentException e) {
            return null;
        }
        List<BuddyProposedWorkout> workouts = new ArrayList<>();
        JsonNode list = p.get("workouts");
        if (list != null && !list.isNull()) {
            if (!list.isArray() || list.size() > MAX_WORKOUTS) {
                return null;
            }
            for (JsonNode w : list) {
                try {
                    Integer typeId = intIn(w.get("workoutTypeId"), 1, Integer.MAX_VALUE);
                    Integer minutes = intIn(w.get("minutes"), 1, 600);
                    if (typeId == null || minutes == null || !workoutTypes.containsKey(typeId.longValue())) {
                        return null;
                    }
                    workouts.add(new BuddyProposedWorkout(typeId.longValue(), workoutTypes.get(typeId.longValue()), minutes));
                } catch (IllegalArgumentException e) {
                    return null;
                }
            }
        }
        if (steps == null && sleep == null && water == null && workouts.isEmpty()) {
            return null;
        }
        return new BuddyLogProposal(date, steps, sleep, water, workouts);
    }

    /** null for a missing value; IllegalArgumentException for a non-integer or out-of-range value. */
    private static Integer intIn(JsonNode node, int min, int max) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isIntegralNumber() || !node.canConvertToInt() || node.intValue() < min || node.intValue() > max) {
            throw new IllegalArgumentException("out of range");
        }
        return node.intValue();
    }
}
