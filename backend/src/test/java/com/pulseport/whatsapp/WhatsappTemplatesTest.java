package com.pulseport.whatsapp;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** M7.11: built-in wording, placeholder checks and filling. */
class WhatsappTemplatesTest {

    private static final WhatsappTemplates.Values VALUES =
            new WhatsappTemplates.Values("Rahul Sharma", "Monthly", LocalDate.of(2026, 11, 5), 12L, "Iron Temple", "Kothrud");

    @Test
    void fillsEveryPlaceholderWithTheFirstNameAndALocalDate() {
        assertThat(WhatsappTemplates.render("Hi {name}, {plan} at {gym} ({branch}) ends {date}; {days} days", TemplateLanguage.ENGLISH, VALUES))
                .isEqualTo("Hi Rahul, Monthly at Iron Temple (Kothrud) ends 5 Nov 2026; 12 days");
        assertThat(WhatsappTemplates.render("{date}", TemplateLanguage.HINDI, VALUES)).isEqualTo("5 नवंबर 2026");
    }

    @Test
    void missingValuesAreLeftEmptyAndDollarSignsAreSafe() {
        var empty = new WhatsappTemplates.Values(null, null, null, null, "Gym $1", null);
        assertThat(WhatsappTemplates.render("Hi {name}! {plan}{date}{days} at {gym}", TemplateLanguage.ENGLISH, empty))
                .isEqualTo("Hi !  at Gym $1");
    }

    @Test
    void reportsUnknownPlaceholders() {
        assertThat(WhatsappTemplates.unknownPlaceholders("Hi {name}, pay {amount} by {Date} {}")).containsExactly("{amount}", "{Date}", "{}");
        assertThat(WhatsappTemplates.unknownPlaceholders("Hi {name}")).isEmpty();
    }

    @Test
    void everyDefaultExistsInBothLanguagesAndUsesOnlyKnownPlaceholders() {
        for (WhatsappKind kind : WhatsappKind.values()) {
            for (TemplateLanguage language : TemplateLanguage.values()) {
                String body = WhatsappTemplates.defaultBody(kind, language);
                assertThat(body).as("%s %s", kind, language).isNotBlank().hasSizeLessThanOrEqualTo(WhatsappTemplates.MAX_LENGTH);
                assertThat(WhatsappTemplates.unknownPlaceholders(body)).isEmpty();
            }
        }
    }

    @Test
    void uiLanguageCodesMapToTemplateLanguages() {
        assertThat(TemplateLanguage.ofUiLanguage("hi")).isEqualTo(TemplateLanguage.HINDI);
        assertThat(TemplateLanguage.ofUiLanguage("en")).isEqualTo(TemplateLanguage.ENGLISH);
        assertThat(TemplateLanguage.ofUiLanguage(null)).isEqualTo(TemplateLanguage.ENGLISH);
    }
}
