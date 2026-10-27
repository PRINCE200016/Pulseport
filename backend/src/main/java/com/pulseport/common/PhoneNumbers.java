package com.pulseport.common;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;

import java.io.IOException;

/**
 * One canonical form for Indian mobile numbers (Round 1 #7, D68), so "+91 98765-43210", "098765 43210"
 * and "9876543210" are the same phone when stored and compared. Spaces, dashes, dots and brackets are
 * removed; then a leading +91 / 91 (12 digits) or 0 (11 digits) is dropped. Anything else is returned
 * as typed, so the usual {@link ValidationPatterns#INDIAN_MOBILE} check still rejects it.
 * scripts/report-duplicate-phones.sql applies the same rule in SQL.
 */
public final class PhoneNumbers {

    private PhoneNumbers() {}

    public static String normalize(String phone) {
        if (phone == null) return null;
        String trimmed = phone.trim();
        String compact = trimmed.replaceAll("[\\s\\-.()]", "");
        if (compact.startsWith("+")) {
            compact = compact.substring(1);
        }
        if (!compact.matches("\\d+")) return trimmed;
        if (compact.length() == 12 && compact.startsWith("91")) return compact.substring(2);
        if (compact.length() == 11 && compact.startsWith("0")) return compact.substring(1);
        return compact;
    }

    /** For request DTO phone fields: {@code @JsonDeserialize(using = PhoneNumbers.Json.class)}. */
    public static class Json extends StdDeserializer<String> {

        public Json() {
            super(String.class);
        }

        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            return normalize(parser.getValueAsString());
        }
    }
}
