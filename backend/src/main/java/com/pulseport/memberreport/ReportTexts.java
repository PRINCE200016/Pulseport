package com.pulseport.memberreport;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseport.health.BodyPart;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Pulsy's words for a member report (D97). The rules write the fallback text from message keys in
 * English or Hindi, so a report always has text; the AI prompt sends numbers only (the first name is the
 * only personal data) and its JSON answer must pass {@link ReportContent#valid()}.
 */
final class ReportTexts {

    private static final ObjectMapper JSON = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private static final Map<String, String> EN = Map.ofEntries(
            Map.entry("week", "week"), Map.entry("month", "month"),
            Map.entry("good.visitsUp", "You came to the gym on {0} days, up from {1}."),
            Map.entry("good.visits", "You came to the gym on {0} days."),
            Map.entry("good.workouts", "You logged {0} workouts ({1} minutes)."),
            Map.entry("good.steps", "You hit your step goal on {0} days."),
            Map.entry("good.xp", "You earned {0} XP."),
            Map.entry("good.levelUp", "You reached level {0}."),
            Map.entry("good.start", "A fresh {0} starts now, and Pulsy is with you."),
            Map.entry("bad.visitsDown", "Visits dropped from {0} to {1}."),
            Map.entry("bad.noVisits", "No gym visits this {0}."),
            Map.entry("bad.missed", "You did not train {0}."),
            Map.entry("bad.sleep", "Sleep averaged {0} hours, below your {1}-hour goal."),
            Map.entry("bad.water", "Water averaged {0} glasses of your {1}."),
            Map.entry("bad.steps", "Steps averaged {0}, below your {1} goal."),
            Map.entry("bad.none", "No big mistakes this {0}. Keep it up."),
            Map.entry("fix.visits", "Next {0}, come to the gym more often."),
            Map.entry("fix.missed", "Next {0}, give {1} a session."),
            Map.entry("fix.sleep", "Next {0}, protect your sleep."),
            Map.entry("fix.water", "Next {0}, drink more water through the day."),
            Map.entry("fix.steps", "Next {0}, walk a little more each day."),
            Map.entry("fix.keep", "Next {0}, keep the same rhythm."),
            Map.entry("act.visits", "Plan {0} gym visits and put them in your calendar."),
            Map.entry("act.missed", "Add one {0} workout."),
            Map.entry("act.sleep", "Go to bed 30 minutes earlier on 4 nights."),
            Map.entry("act.water", "Drink a glass of water with every meal."),
            Map.entry("act.steps", "Take a 15-minute walk after dinner."),
            Map.entry("act.log", "Log each workout right after training."),
            Map.entry("act.rest", "Keep one full rest day."),
            Map.entry("act.goal", "Hit your step goal on 4 days."),
            Map.entry("part.CHEST", "chest"), Map.entry("part.BACK", "back"), Map.entry("part.SHOULDERS", "shoulders"),
            Map.entry("part.ARMS", "arms"), Map.entry("part.LEGS", "legs"), Map.entry("part.CORE", "core"),
            Map.entry("part.CARDIO", "cardio"), Map.entry("part.FLEXIBILITY", "flexibility"), Map.entry("and", "and"));

    private static final Map<String, String> HI = Map.ofEntries(
            Map.entry("week", "हफ़्ते"), Map.entry("month", "महीने"),
            Map.entry("good.visitsUp", "आप {0} दिन जिम आए, पिछली बार {1} दिन।"),
            Map.entry("good.visits", "आप {0} दिन जिम आए।"),
            Map.entry("good.workouts", "आपने {0} वर्कआउट दर्ज किए ({1} मिनट)।"),
            Map.entry("good.steps", "आपने {0} दिन स्टेप्स का लक्ष्य पूरा किया।"),
            Map.entry("good.xp", "आपने {0} XP कमाए।"),
            Map.entry("good.levelUp", "आप लेवल {0} पर पहुँचे।"),
            Map.entry("good.start", "नया {0} शुरू हो रहा है, Pulsy आपके साथ है।"),
            Map.entry("bad.visitsDown", "जिम आना {0} से घटकर {1} दिन रह गया।"),
            Map.entry("bad.noVisits", "इस {0} जिम नहीं आए।"),
            Map.entry("bad.missed", "आपने {0} की ट्रेनिंग नहीं की।"),
            Map.entry("bad.sleep", "नींद औसतन {0} घंटे रही, लक्ष्य {1} घंटे है।"),
            Map.entry("bad.water", "पानी औसतन {0} गिलास रहा, लक्ष्य {1} है।"),
            Map.entry("bad.steps", "स्टेप्स औसतन {0} रहे, लक्ष्य {1} है।"),
            Map.entry("bad.none", "इस {0} कोई बड़ी गलती नहीं। ऐसे ही चलते रहें।"),
            Map.entry("fix.visits", "अगले {0}, जिम ज़्यादा बार आएँ।"),
            Map.entry("fix.missed", "अगले {0}, {1} को एक सेशन दें।"),
            Map.entry("fix.sleep", "अगले {0}, अपनी नींद पूरी करें।"),
            Map.entry("fix.water", "अगले {0}, दिन भर ज़्यादा पानी पिएँ।"),
            Map.entry("fix.steps", "अगले {0}, रोज़ थोड़ा ज़्यादा चलें।"),
            Map.entry("fix.keep", "अगले {0}, यही रफ़्तार बनाए रखें।"),
            Map.entry("act.visits", "{0} बार जिम जाने की योजना बनाएँ और कैलेंडर में लिखें।"),
            Map.entry("act.missed", "{0} का एक वर्कआउट जोड़ें।"),
            Map.entry("act.sleep", "4 रातें 30 मिनट जल्दी सोएँ।"),
            Map.entry("act.water", "हर खाने के साथ एक गिलास पानी पिएँ।"),
            Map.entry("act.steps", "रात के खाने के बाद 15 मिनट टहलें।"),
            Map.entry("act.log", "हर वर्कआउट के बाद तुरंत दर्ज करें।"),
            Map.entry("act.rest", "एक पूरा आराम का दिन रखें।"),
            Map.entry("act.goal", "4 दिन स्टेप्स का लक्ष्य पूरा करें।"),
            Map.entry("part.CHEST", "छाती"), Map.entry("part.BACK", "पीठ"), Map.entry("part.SHOULDERS", "कंधों"),
            Map.entry("part.ARMS", "बाहों"), Map.entry("part.LEGS", "पैरों"), Map.entry("part.CORE", "कोर"),
            Map.entry("part.CARDIO", "कार्डियो"), Map.entry("part.FLEXIBILITY", "लचीलेपन"), Map.entry("and", "और"));

    private ReportTexts() {}

    /** The rule-based text: up to two good things, up to two mistakes, one focus and three actions. */
    static ReportContent rules(ReportStats s, ReportPeriod period, String lang) {
        Map<String, String> t = "hi".equals(lang) ? HI : EN;
        String p = t.get(period == ReportPeriod.WEEK ? "week" : "month");

        List<String> good = new ArrayList<>();
        if (s.visitDays() > s.previousVisitDays() && s.previousVisitDays() > 0) {
            good.add(f(t, "good.visitsUp", s.visitDays(), s.previousVisitDays()));
        } else if (s.visitDays() > 0) {
            good.add(f(t, "good.visits", s.visitDays()));
        }
        if (s.workouts().sessions() > 0) good.add(f(t, "good.workouts", s.workouts().sessions(), s.workouts().minutes()));
        if (good.size() < 2 && s.steps().goalDays() > 0) good.add(f(t, "good.steps", s.steps().goalDays()));
        if (good.size() < 2 && s.xp().levelEnd() > s.xp().levelStart()) good.add(f(t, "good.levelUp", s.xp().levelEnd()));
        if (good.size() < 2 && s.xp().earned() > 0) good.add(f(t, "good.xp", s.xp().earned()));
        if (good.isEmpty()) good.add(f(t, "good.start", p));

        // Issues in priority order: each gives a mistake sentence, a focus sentence and an action
        Map<String, String[]> issues = new LinkedHashMap<>();
        if (s.visitDays() == 0) {
            issues.put("visits", new String[] {f(t, "bad.noVisits", p), f(t, "fix.visits", p), f(t, "act.visits", visitTarget(period))});
        } else if (s.visitDays() < s.previousVisitDays()) {
            issues.put("visits", new String[] {f(t, "bad.visitsDown", s.previousVisitDays(), s.visitDays()), f(t, "fix.visits", p),
                    f(t, "act.visits", Math.max(s.previousVisitDays(), visitTarget(period)))});
        }
        boolean trainedParts = !s.workouts().parts().isEmpty();
        if (trainedParts && !s.workouts().missed().isEmpty()) {
            List<BodyPart> missed = s.workouts().missed();
            String names = join(t, missed.stream().map(m -> t.get("part." + m.name())).toList());
            issues.put("missed", new String[] {f(t, "bad.missed", names), f(t, "fix.missed", p, t.get("part." + missed.get(0).name())),
                    f(t, "act.missed", t.get("part." + missed.get(0).name()))});
        }
        if (s.sleep().avgMinutes() != null && s.sleep().avgMinutes() < s.sleep().goalMinutes() * 0.9) {
            issues.put("sleep", new String[] {f(t, "bad.sleep", hours(s.sleep().avgMinutes()), hours(s.sleep().goalMinutes())),
                    f(t, "fix.sleep", p), t.get("act.sleep")});
        }
        if (s.water().avgGlasses() != null && s.water().avgGlasses().doubleValue() < s.water().goal() * 0.8) {
            issues.put("water", new String[] {f(t, "bad.water", s.water().avgGlasses().stripTrailingZeros().toPlainString(),
                    s.water().goal()), f(t, "fix.water", p), t.get("act.water")});
        }
        if (s.steps().avg() != null && s.steps().avg() < s.steps().goal() * 0.8) {
            issues.put("steps", new String[] {f(t, "bad.steps", s.steps().avg(), s.steps().goal()), f(t, "fix.steps", p), t.get("act.steps")});
        }

        List<String[]> list = new ArrayList<>(issues.values());
        String mistakes = list.isEmpty() ? f(t, "bad.none", p)
                : String.join(" ", list.stream().limit(2).map(i -> i[0]).toList());
        String fixNext = list.isEmpty() ? f(t, "fix.keep", p) : list.get(0)[1];
        List<String> actions = new ArrayList<>(list.stream().map(i -> i[2]).limit(3).toList());
        for (String fallback : List.of(t.get("act.log"), t.get("act.goal"), t.get("act.rest"))) {
            if (actions.size() < 3 && !actions.contains(fallback)) actions.add(fallback);
        }
        return new ReportContent(String.join(" ", good.stream().limit(2).toList()), mistakes, fixNext, List.copyOf(actions));
    }

    static String systemPrompt(String gymName, ReportPeriod period, String lang) {
        String span = period == ReportPeriod.WEEK ? "weekly" : "monthly";
        String next = period == ReportPeriod.WEEK ? "week" : "month";
        return "You are Pulsy, the friendly AI workout buddy of the gym " + gymName.replace("\"", "") + ". Write the member's " + span
                + " report in " + ("hi".equals(lang) ? "simple Hindi in Devanagari script" : "simple English") + ", warm and direct. "
                + "Use only the numbers given; never invent numbers, names or medical advice. Address the member by first name once. "
                + "Reply with JSON only, exactly: {\"wentWell\": string, \"mistakes\": string, \"fixNext\": string, "
                + "\"actions\": [string, string, string]}. wentWell: what went well (at most 2 short sentences). mistakes: what went "
                + "wrong (at most 2 short sentences; say kindly if nothing did). fixNext: the one thing to fix next " + next + " (1 sentence). "
                + "actions: exactly 3 concrete, doable actions for next " + next + ", each under 90 characters. "
                + "Each text field under 300 characters.";
    }

    /** The numbers for the AI: the first name only, no other personal data. */
    static String userMessage(String firstName, ReportPeriod period, ReportStats stats) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("firstName", firstName);
        input.put("period", period.name());
        input.put("stats", stats);
        try {
            return JSON.writeValueAsString(input);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot write the report numbers", e);
        }
    }

    /** The AI's answer as content when it is JSON of the right shape (code fences tolerated), else empty. */
    static Optional<ReportContent> parse(String text) {
        if (text == null) return Optional.empty();
        String body = text.strip();
        int open = body.indexOf('{');
        int close = body.lastIndexOf('}');
        if (open < 0 || close <= open) return Optional.empty();
        try {
            ReportContent content = JSON.readValue(body.substring(open, close + 1), ReportContent.class);
            return content != null && content.valid() ? Optional.of(content.stripped()) : Optional.empty();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /** The first word of the full name, at most 30 characters: the only personal data the AI sees. */
    static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) return "";
        String first = fullName.strip().split("\\s+")[0];
        return first.length() > 30 ? first.substring(0, 30) : first;
    }

    private static int visitTarget(ReportPeriod period) {
        return period == ReportPeriod.WEEK ? 3 : 12;
    }

    private static String hours(int minutes) {
        return BigDecimal.valueOf(minutes).divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static String join(Map<String, String> t, List<String> names) {
        if (names.size() == 1) return names.get(0);
        return String.join(", ", names.subList(0, names.size() - 1)) + " " + t.get("and") + " " + names.get(names.size() - 1);
    }

    private static String f(Map<String, String> t, String key, Object... args) {
        String s = t.get(key);
        for (int i = 0; i < args.length; i++) s = s.replace("{" + i + "}", String.valueOf(args[i]));
        return s;
    }
}
