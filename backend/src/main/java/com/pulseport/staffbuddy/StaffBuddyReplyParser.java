package com.pulseport.staffbuddy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseport.security.Role;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.ActionItem;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.Draft;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Reads the model's JSON (D38). Actions outside the caller's catalogue are dropped, so the model can never
 * offer a screen the role cannot open; drafts are kept only for gym staff, with a known kind and within the
 * announcement form's limits (title 120, message 2000; reminders 500).
 */
final class StaffBuddyReplyParser {

    static final int MAX_REPLY_CHARS = 1200;
    static final int MAX_ACTIONS = 3;
    static final int MAX_TITLE = 120;
    static final int MAX_ANNOUNCEMENT = 1000;
    static final int MAX_REMINDER = 500;
    private static final ObjectMapper JSON = new ObjectMapper();

    record Parsed(String reply, List<ActionItem> actions, Draft draft) {}

    private StaffBuddyReplyParser() {}

    /** @return null when the text is not a usable reply (the caller then answers with the fallback) */
    static Parsed parse(String text, Role role, StaffBuddyFacts.Facts facts) {
        JsonNode root;
        try {
            root = JSON.readTree(strip(text));
        } catch (IOException e) {
            return null;
        }
        if (root == null || !root.isObject() || !root.path("reply").isTextual() || root.path("reply").asText().isBlank()) {
            return null;
        }
        String reply = cut(root.path("reply").asText().strip(), MAX_REPLY_CHARS);
        return new Parsed(reply, actions(root.path("actions"), role, facts), draft(root.path("draft"), role));
    }

    private static List<ActionItem> actions(JsonNode node, Role role, StaffBuddyFacts.Facts facts) {
        Set<StaffBuddyAction> picked = new LinkedHashSet<>();
        if (node.isArray()) {
            for (JsonNode item : node) {
                try {
                    StaffBuddyAction action = StaffBuddyAction.valueOf(item.asText().strip());
                    if (action.allowedFor(role)) {
                        picked.add(action);
                    }
                } catch (IllegalArgumentException ignored) {
                    // not in the catalogue: dropped
                }
                if (picked.size() == MAX_ACTIONS) {
                    break;
                }
            }
        }
        List<ActionItem> items = new ArrayList<>();
        for (StaffBuddyAction action : picked) {
            Long count = facts.counts().get(action);
            items.add(new ActionItem(action, count));
        }
        return items;
    }

    private static Draft draft(JsonNode node, Role role) {
        if (role == Role.PLATFORM_ADMIN || !node.isObject()) {
            return null;
        }
        String kind = node.path("kind").asText("");
        String text = node.path("text").asText("").strip();
        String title = node.path("title").asText("").strip();
        if (text.isEmpty()) {
            return null;
        }
        if (Draft.ANNOUNCEMENT.equals(kind)) {
            if (title.isEmpty()) {
                return null;
            }
            return new Draft(kind, cut(title, MAX_TITLE), cut(text, MAX_ANNOUNCEMENT));
        }
        if (Draft.REMINDER.equals(kind)) {
            return new Draft(kind, null, cut(text, MAX_REMINDER));
        }
        return null;
    }

    private static String cut(String text, int max) {
        return text.length() > max ? text.substring(0, max).strip() : text;
    }

    /** Removes a ```json fence some models add despite the JSON response type. */
    private static String strip(String text) {
        String t = text == null ? "" : text.strip();
        if (t.startsWith("```")) {
            t = t.replaceFirst("^```[a-zA-Z]*", "").replaceFirst("```$", "").strip();
        }
        return t;
    }
}
