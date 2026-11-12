package com.pulseport.memberreport;

import com.pulseport.health.BodyPart;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** D97: the rules text, the AI answer check and the personal data the AI may see. */
class ReportTextsTest {

    static ReportStats stats(int visits, int previous, List<BodyPart> missed) {
        return new ReportStats(7, visits, previous, 2, 7 - visits,
                new ReportStats.Steps(5000, 8000, 1, 5), new ReportStats.Sleep(300, 450, 5),
                new ReportStats.Water(new BigDecimal("4.0"), 8, 5), new ReportStats.Weight(null, null, null),
                new ReportStats.Mood(new BigDecimal("3.5"), 4),
                new ReportStats.Workouts(2, 90, new BigDecimal("3.5"), List.of(new ReportStats.PartCount(BodyPart.CHEST, 2)), missed),
                new ReportStats.Xp(220, 2, 3));
    }

    @Test
    @DisplayName("rules: went well, mistakes, a focus and exactly three actions, in English and Hindi; always valid")
    void rules() {
        ReportContent en = ReportTexts.rules(stats(2, 4, List.of(BodyPart.LEGS, BodyPart.CORE)), ReportPeriod.WEEK, "en");
        assertThat(en.valid()).isTrue();
        assertThat(en.wentWell()).contains("2 days").contains("2 workouts");
        assertThat(en.mistakes()).contains("Visits dropped from 4 to 2").contains("legs and core");
        assertThat(en.fixNext()).isEqualTo("Next week, come to the gym more often.");
        assertThat(en.actions()).hasSize(3).contains("Add one legs workout.");

        ReportContent hi = ReportTexts.rules(stats(2, 4, List.of(BodyPart.LEGS)), ReportPeriod.MONTH, "hi");
        assertThat(hi.valid()).isTrue();
        assertThat(hi.mistakes()).contains("पैरों");
        assertThat(hi.actions()).hasSize(3);

        ReportContent nothing = ReportTexts.rules(new ReportStats(7, 0, 0, 0, 7, new ReportStats.Steps(null, 8000, 0, 0),
                new ReportStats.Sleep(null, 450, 0), new ReportStats.Water(null, 8, 0), new ReportStats.Weight(null, null, null),
                new ReportStats.Mood(null, 0), new ReportStats.Workouts(0, 0, null, List.of(), BodyPart.STRENGTH.stream().sorted().toList()),
                new ReportStats.Xp(0, 1, 1)), ReportPeriod.WEEK, "en");
        assertThat(nothing.valid()).isTrue();
        assertThat(nothing.wentWell()).startsWith("A fresh week");
        assertThat(nothing.mistakes()).isEqualTo("No gym visits this week.");
    }

    @Test
    @DisplayName("the AI answer must be JSON with three sections and exactly three short actions; fences tolerated")
    void parse() {
        String good = "{\"wentWell\": \"Great week, Asha!\", \"mistakes\": \"Sleep was short.\", \"fixNext\": \"Sleep more.\", "
                + "\"actions\": [\"Bed by 10\", \"Walk 15 min\", \"Log workouts\"], \"extra\": 1}";
        assertThat(ReportTexts.parse(good)).isPresent();
        assertThat(ReportTexts.parse("```json\n" + good + "\n```")).isPresent();
        assertThat(ReportTexts.parse(good.replace(", \"Log workouts\"", ""))).isEmpty();
        assertThat(ReportTexts.parse(good.replace("\"Sleep more.\"", "\"\""))).isEmpty();
        assertThat(ReportTexts.parse(good.replace("Bed by 10", "x".repeat(200)))).isEmpty();
        assertThat(ReportTexts.parse("Sorry, I cannot help")).isEmpty();
        assertThat(ReportTexts.parse(null)).isEmpty();
    }

    @Test
    @DisplayName("the AI sees the first name and numbers only")
    void numbersOnly() {
        assertThat(ReportTexts.firstName("  Asha Kumari Verma ")).isEqualTo("Asha");
        String message = ReportTexts.userMessage("Asha", ReportPeriod.WEEK, stats(3, 2, List.of()));
        assertThat(message).contains("\"firstName\":\"Asha\"").contains("\"visitDays\":3").doesNotContain("Verma");
    }
}
