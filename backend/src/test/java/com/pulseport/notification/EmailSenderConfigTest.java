package com.pulseport.notification;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(OutputCaptureExtension.class)
class EmailSenderConfigTest {

    private static MailProperties properties(MailProvider provider, String apiKey, String from) {
        return new MailProperties(provider, from, "PulsePort", false,
                new MailProperties.Brevo(apiKey, null, null, null));
    }

    @Test
    void productionRefusesTheLoggingProvider() {
        assertThatThrownBy(() -> EmailSenderConfig.validate(properties(MailProvider.LOGGING, null, "a@b.com"), true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MAIL_PROVIDER must be BREVO");
    }

    @Test
    void productionRefusesSmtp() {
        assertThatThrownBy(() -> EmailSenderConfig.validate(properties(MailProvider.SMTP, null, "a@b.com"), true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MAIL_PROVIDER must be BREVO");
    }

    @Test
    void brevoRequiresAnApiKey() {
        assertThatThrownBy(() -> EmailSenderConfig.validate(properties(MailProvider.BREVO, " ", "a@b.com"), true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BREVO_API_KEY");
        assertThatThrownBy(() -> EmailSenderConfig.validate(properties(MailProvider.BREVO, null, "a@b.com"), false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BREVO_API_KEY");
    }

    @Test
    void brevoRequiresASender() {
        assertThatThrownBy(() -> EmailSenderConfig.validate(properties(MailProvider.BREVO, "key", ""), true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MAIL_FROM");
    }

    @Test
    void acceptsValidConfigurations() {
        assertThatCode(() -> EmailSenderConfig.validate(properties(MailProvider.BREVO, "key", "a@b.com"), true))
                .doesNotThrowAnyException();
        assertThatCode(() -> EmailSenderConfig.validate(properties(MailProvider.LOGGING, null, "a@b.com"), false))
                .doesNotThrowAnyException();
        assertThatCode(() -> EmailSenderConfig.validate(properties(MailProvider.SMTP, null, "a@b.com"), false))
                .doesNotThrowAnyException();
    }

    @Test
    void loggingSenderHidesOneTimeCodesUnlessAllowed(CapturedOutput output) {
        EmailMessage otp = new EmailMessage("asha@example.com", "Reset", "Your code is 551203", true);
        EmailMessage plain = new EmailMessage("asha@example.com", "Approved", "Your gym was approved", false);

        new LoggingEmailSender(false).send(otp);
        new LoggingEmailSender(false).send(plain);
        assertThat(output.getAll())
                .doesNotContain("551203")
                .contains(LoggingEmailSender.HIDDEN_BODY)
                .contains("Your gym was approved");

        new LoggingEmailSender(true).send(otp);
        assertThat(output.getAll()).contains("551203");
    }
}
