package com.pulseport.common;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Benefit lines of a subscription or membership plan (D47): trimmed, blank lines dropped and
 * repeats removed (ignoring case), in the order the admin entered them. Request validation already
 * limits the list to {@link #MAX_ITEMS} lines of at most {@link #MAX_LENGTH} characters.
 */
public final class PlanBenefits {

    public static final int MAX_ITEMS = 12;
    public static final int MAX_LENGTH = 80;
    public static final int MAX_DESCRIPTION = 200;

    private PlanBenefits() {}

    public static List<String> normalise(List<String> benefits) {
        if (benefits == null) return new ArrayList<>();
        Map<String, String> unique = new LinkedHashMap<>();
        for (String benefit : benefits) {
            if (benefit == null) continue;
            String text = benefit.strip().replaceAll("\\s+", " ");
            if (!text.isEmpty()) unique.putIfAbsent(text.toLowerCase(Locale.ROOT), text);
        }
        return new ArrayList<>(unique.values());
    }

    /** Null for a blank description. */
    public static String description(String description) {
        if (description == null) return null;
        String text = description.strip();
        return text.isEmpty() ? null : text;
    }

    /** Never null for older rows read before V19 defaults applied. */
    public static List<String> orEmpty(List<String> benefits) {
        return benefits == null ? List.of() : List.copyOf(benefits);
    }
}
