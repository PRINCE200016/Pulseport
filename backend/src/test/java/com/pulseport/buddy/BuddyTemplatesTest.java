package com.pulseport.buddy;

import com.pulseport.member.BuddyLanguage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.pulseport.buddy.BuddyTemplateCategory.*;
import static org.assertj.core.api.Assertions.assertThat;

class BuddyTemplatesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 12);

    private static BuddyMessageTemplate t(BuddyTemplateCategory c, BuddyLanguage l, String condition, String text) {
        return BuddyMessageTemplate.builder().category(c).language(l).conditionKey(condition).messageText(text).active(true).build();
    }

    private static final List<BuddyMessageTemplate> TEMPLATES = List.of(
            t(MORNING, BuddyLanguage.HINGLISH, "ANY", "Good morning! {buddy} yahan hai"),
            t(MORNING, BuddyLanguage.HINGLISH, "YESTERDAY_STEPS_GOAL_MET", "Kal {steps} steps!"),
            t(MORNING, BuddyLanguage.ENGLISH, "ANY", "Good morning from {buddy}"),
            t(MORNING, BuddyLanguage.HINDI, "ANY", "सुप्रभात!"),
            t(GOAL_HIT, BuddyLanguage.ENGLISH, "STEPS_GOAL", "Step goal done! {steps} steps"),
            t(GOAL_HIT, BuddyLanguage.ENGLISH, "ANY", "Goal reached!"),
            t(STREAK, BuddyLanguage.ENGLISH, "ANY", "{streak}-day streak"),
            t(COMEBACK, BuddyLanguage.ENGLISH, "ANY", "You're back!"),
            t(LOG_REACTION, BuddyLanguage.ENGLISH, "SLEEP_LT_360", "Only {sleep} h of sleep"),
            t(LOG_REACTION, BuddyLanguage.ENGLISH, "WORKOUT_LOGGED", "{minutes} min workout"),
            t(LOG_REACTION, BuddyLanguage.ENGLISH, "ANY", "Saved."));

    /** Defaults: goals 8000 / 450 / 8, nothing logged, no streak. */
    private static BuddyTemplates.Facts facts(boolean dayLogged, Integer steps, Integer sleep, Integer water, int streak,
                                              LocalDate lastLogged, boolean yLogged, Integer ySteps, Integer ySleep) {
        return new BuddyTemplates.Facts(TODAY, dayLogged, steps, sleep, water, 8000, 450, 8, streak, lastLogged, yLogged, ySteps, ySleep);
    }

    private static String pick(BuddyTemplates.Choice choice, BuddyLanguage language) {
        return BuddyTemplates.pick(TEMPLATES, choice, language, Map.of("buddy", "Pulsy"), 0).orElse(null);
    }

    @Test
    @DisplayName("home: never logged gives a morning message in the member's language with the buddy name")
    void homeFirstDay() {
        BuddyTemplates.Choice choice = BuddyTemplates.forHome(facts(false, null, null, null, 0, null, false, null, null));
        assertThat(choice.category()).isEqualTo(MORNING);
        assertThat(pick(choice, BuddyLanguage.HINGLISH)).isEqualTo("Good morning! Pulsy yahan hai");
        assertThat(pick(choice, BuddyLanguage.HINDI)).isEqualTo("सुप्रभात!");
        assertThat(pick(choice, BuddyLanguage.ENGLISH)).isEqualTo("Good morning from Pulsy");
    }

    @Test
    @DisplayName("home priority: comeback, then goal hit today, then streak, then morning from yesterday")
    void homePriority() {
        assertThat(BuddyTemplates.forHome(facts(false, null, null, null, 0, TODAY.minusDays(3), false, null, null)).category())
                .isEqualTo(COMEBACK);
        // missed only yesterday: still a morning message, not a comeback
        BuddyTemplates.Choice missedOne = BuddyTemplates.forHome(facts(false, null, null, null, 0, TODAY.minusDays(2), false, null, null));
        assertThat(missedOne.category()).isEqualTo(MORNING);
        assertThat(missedOne.conditions()).containsExactly("YESTERDAY_NOT_LOGGED");

        BuddyTemplates.Choice goal = BuddyTemplates.forHome(facts(true, 9200, null, null, 5, TODAY, true, 4000, null));
        assertThat(goal.category()).isEqualTo(GOAL_HIT);
        assertThat(pick(goal, BuddyLanguage.ENGLISH)).isEqualTo("Step goal done! 9,200 steps");

        BuddyTemplates.Choice streak = BuddyTemplates.forHome(facts(false, null, null, null, 4, TODAY.minusDays(1), true, 3000, null));
        assertThat(streak.category()).isEqualTo(STREAK);
        assertThat(pick(streak, BuddyLanguage.ENGLISH)).isEqualTo("4-day streak");

        BuddyTemplates.Choice morning = BuddyTemplates.forHome(facts(false, null, null, null, 1, TODAY.minusDays(1), true, 9100, 420));
        assertThat(morning.conditions()).containsExactly("YESTERDAY_STEPS_GOAL_MET");
        assertThat(pick(morning, BuddyLanguage.HINGLISH)).isEqualTo("Kal 9,100 steps!");
    }

    @Test
    @DisplayName("a language without a matching template falls back to English; a missing category gives nothing")
    void languageFallback() {
        BuddyTemplates.Choice comeback = new BuddyTemplates.Choice(COMEBACK, List.of(), Map.of());
        assertThat(pick(comeback, BuddyLanguage.HINDI)).isEqualTo("You're back!");
        assertThat(pick(new BuddyTemplates.Choice(AI_UNAVAILABLE, List.of(), Map.of()), BuddyLanguage.ENGLISH)).isNull();
    }

    @Test
    @DisplayName("log reactions: goal hit and streak only for today; conditions before ANY; inactive templates ignored")
    void logReactions() {
        BuddyTemplates.Facts shortSleep = facts(true, 3000, 300, null, 0, TODAY, false, null, null);
        assertThat(pick(BuddyTemplates.forLogReaction(shortSleep, true, null), BuddyLanguage.ENGLISH)).isEqualTo("Only 5 h of sleep");
        assertThat(pick(BuddyTemplates.forLogReaction(shortSleep, true, 45), BuddyLanguage.ENGLISH)).isEqualTo("45 min workout");

        BuddyTemplates.Facts goal = facts(true, 8000, null, null, 6, TODAY, true, null, null);
        assertThat(BuddyTemplates.forLogReaction(goal, true, null).category()).isEqualTo(GOAL_HIT);
        assertThat(BuddyTemplates.forLogReaction(goal, false, null).category()).isEqualTo(LOG_REACTION);
        assertThat(BuddyTemplates.forLogReaction(facts(true, 100, null, null, 6, TODAY, true, null, null), true, null).category())
                .isEqualTo(STREAK);

        BuddyMessageTemplate inactive = t(LOG_REACTION, BuddyLanguage.ENGLISH, "ANY", "never");
        inactive.setActive(false);
        assertThat(BuddyTemplates.pick(List.of(inactive), new BuddyTemplates.Choice(LOG_REACTION, List.of(), Map.of()),
                BuddyLanguage.ENGLISH, Map.of(), 0)).isEmpty();
    }

    @Test
    @DisplayName("a template whose placeholder has no value is skipped instead of showing a raw {placeholder}")
    void missingValueSkipsTemplate() {
        // GOAL_HIT STEPS_GOAL needs {steps}; without it the ANY template is used
        BuddyTemplates.Choice choice = new BuddyTemplates.Choice(GOAL_HIT, List.of("STEPS_GOAL"), Map.of());
        assertThat(pick(choice, BuddyLanguage.ENGLISH)).isEqualTo("Goal reached!");
    }

    @Test
    void formatsNumbers() {
        assertThat(BuddyTemplates.steps(100000)).isEqualTo("100,000");
        assertThat(BuddyTemplates.hours(420)).isEqualTo("7");
        assertThat(BuddyTemplates.hours(390)).isEqualTo("6.5");
        assertThat(BuddyTemplates.placeholders("{a} and {b} {a}")).containsExactly("a", "b");
    }
}
