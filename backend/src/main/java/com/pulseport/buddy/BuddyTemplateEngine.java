package com.pulseport.buddy;

import com.pulseport.member.BuddyLanguage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Picks a Buddy template message (spec 10.2, M5.2); no AI call. Among the active templates of the
 * category and language, a template whose condition the data meets is preferred over an ANY one;
 * templates whose placeholders the caller cannot fill are skipped. The choice is deterministic:
 * {@code floorMod(seed, candidates)} over the candidates in id order, so a caller decides how often
 * the message changes (Home passes member and day, so it stays the same all day). No template in the
 * language falls back to ENGLISH, then to a fixed safe line.
 */
@Component
@RequiredArgsConstructor
public class BuddyTemplateEngine {

    /** Placeholders a template may use; never the member's name, phone or email. */
    public static final Set<String> PLACEHOLDERS = Set.of("buddy_name", "streak", "days", "steps");

    static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z_]+)}");

    static final Map<BuddyCategory, String> FALLBACK = new EnumMap<>(Map.of(
            BuddyCategory.LOG_REACTION, "Saved! Keep it up.",
            BuddyCategory.MORNING, "Good morning! Let us make today count.",
            BuddyCategory.COMEBACK, "Welcome back! Today is a great day to restart.",
            BuddyCategory.STREAK, "Your streak keeps growing. Well done!",
            BuddyCategory.GOAL_HIT, "Goal reached. Well done!",
            BuddyCategory.LIMIT_REACHED, "That is all for today. Use the quick log form and we will talk tomorrow."));

    private final BuddyMessageTemplateRepository repository;
    private final Clock clock;

    /** A message for the category with no data conditions; changes once per day (platform date). */
    public String pick(BuddyCategory category, BuddyLanguage language, Map<String, ?> vars) {
        return pick(category, language, Set.of(BuddyCondition.ANY), vars, LocalDate.now(clock).toEpochDay());
    }

    /**
     * @param language   the member's Buddy language; null means HINGLISH (BR-17)
     * @param conditions what the data meets, e.g. {@link BuddyCondition#of}; ANY is always allowed
     * @param vars       placeholder values by name (see {@link #PLACEHOLDERS}); may be null
     * @param seed       picks among equally fitting templates; the same seed gives the same message
     */
    public String pick(BuddyCategory category, BuddyLanguage language, Set<BuddyCondition> conditions, Map<String, ?> vars,
                       long seed) {
        Map<String, ?> values = vars == null ? Map.of() : vars;
        BuddyLanguage lang = language == null ? BuddyLanguage.HINGLISH : language;
        String text = choose(repository.findByCategoryAndLanguageAndActiveTrueOrderByIdAsc(category, lang), conditions, values, seed);
        if (text == null && lang != BuddyLanguage.ENGLISH) {
            text = choose(repository.findByCategoryAndLanguageAndActiveTrueOrderByIdAsc(category, BuddyLanguage.ENGLISH),
                    conditions, values, seed);
        }
        return text == null ? FALLBACK.get(category) : render(text, values);
    }

    static String choose(List<BuddyMessageTemplate> templates, Set<BuddyCondition> conditions, Map<String, ?> vars, long seed) {
        List<BuddyMessageTemplate> usable = templates.stream()
                .filter(t -> t.getConditionKey() == BuddyCondition.ANY || conditions.contains(t.getConditionKey()))
                .filter(t -> fillable(t.getMessageText(), vars)).toList();
        List<BuddyMessageTemplate> specific = usable.stream().filter(t -> t.getConditionKey() != BuddyCondition.ANY).toList();
        List<BuddyMessageTemplate> pool = specific.isEmpty() ? usable : specific;
        return pool.isEmpty() ? null : pool.get((int) Math.floorMod(seed, (long) pool.size())).getMessageText();
    }

    static boolean fillable(String text, Map<String, ?> vars) {
        Matcher m = PLACEHOLDER.matcher(text);
        while (m.find()) {
            if (vars.get(m.group(1)) == null) {
                return false;
            }
        }
        return true;
    }

    static String render(String text, Map<String, ?> vars) {
        return PLACEHOLDER.matcher(text).replaceAll(m -> Matcher.quoteReplacement(String.valueOf(vars.get(m.group(1)))));
    }
}
