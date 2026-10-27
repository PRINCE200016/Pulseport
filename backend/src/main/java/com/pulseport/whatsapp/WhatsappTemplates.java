package com.pulseport.whatsapp;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Built-in wording and placeholder filling for the WhatsApp reminders (M7.11, D57). A gym's own
 * template replaces the default for that list and language. Placeholders: {name} (first name),
 * {plan}, {date}, {days}, {gym} and {branch}; a value the row does not have is left empty.
 */
public final class WhatsappTemplates {

    public static final int MAX_LENGTH = 600;
    public static final List<String> PLACEHOLDERS = List.of("name", "plan", "date", "days", "gym", "branch");

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}]*)}");
    private static final DateTimeFormatter EN_DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter HI_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("hi-IN"));

    private static final Map<WhatsappKind, Map<TemplateLanguage, String>> DEFAULTS = new EnumMap<>(WhatsappKind.class);

    static {
        put(WhatsappKind.RENEWAL_DUE,
                "Hi {name}, your {plan} membership at {gym} ends on {date}. Renew at the front desk to keep training without a break. See you soon!",
                "नमस्ते {name}, {gym} में आपकी {plan} मेंबरशिप {date} को खत्म हो रही है। बिना रुके ट्रेनिंग जारी रखने के लिए फ्रंट डेस्क पर रिन्यू करें।");
        put(WhatsappKind.EXPIRED,
                "Hi {name}, we miss you at {gym}! Your {plan} membership ended on {date}. Renew at the front desk and pick up where you left off.",
                "नमस्ते {name}, {gym} में हमें आपकी कमी महसूस हो रही है! आपकी {plan} मेंबरशिप {date} को खत्म हो गई। फ्रंट डेस्क पर रिन्यू करें और फिर से शुरू करें।");
        put(WhatsappKind.BIRTHDAY,
                "Happy birthday, {name}! Everyone at {gym} wishes you a healthy and strong year ahead.",
                "जन्मदिन की बहुत-बहुत शुभकामनाएँ, {name}! {gym} की पूरी टीम की ओर से आपको स्वस्थ और मज़बूत साल की शुभकामनाएँ।");
        put(WhatsappKind.INACTIVE,
                "Hi {name}, we haven't seen you at {gym} for {days} days. Everything okay? Even a short workout today will get you back on track.",
                "नमस्ते {name}, {gym} में आपको {days} दिनों से नहीं देखा। सब ठीक है? आज एक छोटा वर्कआउट भी आपको फिर से ट्रैक पर ला देगा।");
        put(WhatsappKind.FOLLOW_UP,
                "Hi {name}, this is {gym} ({branch}). Thank you for your interest! Would you like to visit for a free trial this week?",
                "नमस्ते {name}, यह {gym} ({branch}) से संदेश है। रुचि दिखाने के लिए धन्यवाद! क्या आप इस हफ़्ते फ्री ट्रायल के लिए आना चाहेंगे?");
        put(WhatsappKind.NOT_COMING,
                "Hi {name}, we haven't seen you at {gym} since {date}. Your next workout is waiting. See you today?",
                "नमस्ते {name}, {gym} में {date} के बाद आपको नहीं देखा। आपका अगला वर्कआउट इंतज़ार कर रहा है। आज मिलते हैं?");
    }

    private WhatsappTemplates() {}

    private static void put(WhatsappKind kind, String english, String hindi) {
        Map<TemplateLanguage, String> byLanguage = new EnumMap<>(TemplateLanguage.class);
        byLanguage.put(TemplateLanguage.ENGLISH, english);
        byLanguage.put(TemplateLanguage.HINDI, hindi);
        DEFAULTS.put(kind, byLanguage);
    }

    public static String defaultBody(WhatsappKind kind, TemplateLanguage language) {
        return DEFAULTS.get(kind).get(language);
    }

    /** Placeholders in the text that are not supported, in order of appearance; empty when the text is fine. */
    public static Set<String> unknownPlaceholders(String body) {
        Set<String> unknown = new LinkedHashSet<>();
        Matcher m = PLACEHOLDER.matcher(body);
        while (m.find()) {
            if (!PLACEHOLDERS.contains(m.group(1))) unknown.add("{" + m.group(1) + "}");
        }
        return unknown;
    }

    /** Values for one row; any may be null. */
    public record Values(String fullName, String plan, LocalDate date, Long days, String gym, String branch) {}

    /** The body with every placeholder replaced; dates are written in the message's language. */
    public static String render(String body, TemplateLanguage language, Values v) {
        Matcher m = PLACEHOLDER.matcher(body);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String value = switch (m.group(1)) {
                case "name" -> firstName(v.fullName());
                case "plan" -> v.plan();
                case "date" -> v.date() == null ? null : v.date().format(language == TemplateLanguage.HINDI ? HI_DATE : EN_DATE);
                case "days" -> v.days() == null ? null : String.valueOf(v.days());
                case "gym" -> v.gym();
                case "branch" -> v.branch();
                default -> m.group();
            };
            m.appendReplacement(out, Matcher.quoteReplacement(value == null ? "" : value));
        }
        m.appendTail(out);
        return out.toString();
    }

    static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) return null;
        return fullName.trim().split("\\s+")[0];
    }
}
