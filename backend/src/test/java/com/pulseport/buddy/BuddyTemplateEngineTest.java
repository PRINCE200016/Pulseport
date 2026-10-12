package com.pulseport.buddy;

import com.pulseport.member.BuddyLanguage;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.pulseport.buddy.BuddyCategory.LOG_REACTION;
import static com.pulseport.buddy.BuddyCategory.MORNING;
import static com.pulseport.buddy.BuddyCondition.ANY;
import static com.pulseport.buddy.BuddyCondition.SLEEP_LT_360;
import static com.pulseport.buddy.BuddyCondition.STEPS_GTE_10000;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BuddyTemplateEngineTest {

    private final BuddyMessageTemplateRepository repository = mock(BuddyMessageTemplateRepository.class);
    private final BuddyTemplateEngine engine = new BuddyTemplateEngine(repository,
            Clock.fixed(Instant.parse("2026-10-12T03:00:00Z"), ZoneOffset.UTC));

    private long nextId = 1;

    private BuddyMessageTemplate t(BuddyCondition condition, String text) {
        return BuddyMessageTemplate.builder().id(nextId++).conditionKey(condition).messageText(text).build();
    }

    private void given(BuddyCategory category, BuddyLanguage language, BuddyMessageTemplate... templates) {
        when(repository.findByCategoryAndLanguageAndActiveTrueOrderByIdAsc(category, language)).thenReturn(List.of(templates));
    }

    @Test
    void aMatchingConditionBeatsAny() {
        given(LOG_REACTION, BuddyLanguage.HINGLISH, t(ANY, "generic"), t(STEPS_GTE_10000, "{steps} steps!"), t(SLEEP_LT_360, "sleep more"));
        Set<BuddyCondition> conditions = BuddyCondition.of(12000, 480, null, 0);
        for (long seed = 0; seed < 5; seed++) {
            assertThat(engine.pick(LOG_REACTION, BuddyLanguage.HINGLISH, conditions, Map.of("steps", 12000), seed))
                    .isEqualTo("12000 steps!");
        }
        assertThat(engine.pick(LOG_REACTION, BuddyLanguage.HINGLISH, Set.of(ANY), Map.of(), 7)).isEqualTo("generic");
    }

    @Test
    void templatesWithPlaceholdersTheCallerCannotFillAreSkipped() {
        given(MORNING, BuddyLanguage.ENGLISH, t(ANY, "Hi from {buddy_name}"), t(ANY, "Morning!"));
        assertThat(engine.pick(MORNING, BuddyLanguage.ENGLISH, Set.of(ANY), Map.of(), 0)).isEqualTo("Morning!");
        assertThat(engine.pick(MORNING, BuddyLanguage.ENGLISH, Set.of(ANY), Map.of("buddy_name", "Pulsy"), 0))
                .isEqualTo("Hi from Pulsy");
    }

    @Test
    void theSeedPicksDeterministicallyAmongEqualCandidates() {
        given(MORNING, BuddyLanguage.HINDI, t(ANY, "a"), t(ANY, "b"), t(ANY, "c"));
        List<String> picked = new ArrayList<>();
        for (long seed = -3; seed < 3; seed++) {
            picked.add(engine.pick(MORNING, BuddyLanguage.HINDI, Set.of(ANY), null, seed));
        }
        assertThat(picked).containsExactly("a", "b", "c", "a", "b", "c");
        assertThat(engine.pick(MORNING, BuddyLanguage.HINDI, Set.of(ANY), null, 4))
                .isEqualTo(engine.pick(MORNING, BuddyLanguage.HINDI, Set.of(ANY), null, 4));
    }

    @Test
    void fallsBackToEnglishThenToAFixedLine() {
        given(MORNING, BuddyLanguage.HINDI);
        given(MORNING, BuddyLanguage.ENGLISH, t(ANY, "english"));
        assertThat(engine.pick(MORNING, BuddyLanguage.HINDI, Map.of())).isEqualTo("english");

        given(LOG_REACTION, BuddyLanguage.HINGLISH);
        given(LOG_REACTION, BuddyLanguage.ENGLISH);
        assertThat(engine.pick(LOG_REACTION, null, Map.of())).isEqualTo(BuddyTemplateEngine.FALLBACK.get(LOG_REACTION));
        for (BuddyCategory category : BuddyCategory.values()) {
            assertThat(BuddyTemplateEngine.FALLBACK.get(category)).isNotBlank().doesNotContain("{");
        }
    }

    @Test
    void conditionsOfADay() {
        assertThat(BuddyCondition.of(null, null, null, 0)).containsExactly(ANY);
        assertThat(BuddyCondition.of(2000, 300, 9, 1)).containsExactlyInAnyOrder(ANY, BuddyCondition.STEPS_LT_3000, SLEEP_LT_360,
                BuddyCondition.WATER_GTE_8, BuddyCondition.WORKOUT_DONE);
        assertThat(BuddyCondition.of(10_000, 420, 7, 0)).containsExactlyInAnyOrder(ANY, STEPS_GTE_10000, BuddyCondition.SLEEP_GTE_420);
    }

    @Test
    void streakMilestones() {
        assertThat(List.of(1, 2, 3, 4, 7, 14, 20, 21, 30, 60).stream().filter(BuddyMessageService::streakMilestone).toList())
                .containsExactly(3, 7, 14, 21, 30, 60);
        assertThat(BuddyMessageService.streakMilestone(0)).isFalse();
    }
}
