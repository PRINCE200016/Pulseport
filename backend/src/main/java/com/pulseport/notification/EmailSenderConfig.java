package com.pulseport.notification;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Chooses the {@link EmailSender} from {@code pulseport.mail.provider} (env MAIL_PROVIDER) and fails
 * fast on unusable configuration (D21):
 * <ul>
 *   <li>prod requires BREVO; LOGGING and SMTP are refused (Render blocks SMTP, logs are not email);</li>
 *   <li>BREVO requires BREVO_API_KEY and MAIL_FROM in every profile.</li>
 * </ul>
 */
@Configuration
@EnableConfigurationProperties(MailProperties.class)
public class EmailSenderConfig {

    @Bean
    public EmailSender emailSender(MailProperties properties, Environment environment,
                                   ObjectProvider<JavaMailSender> javaMailSender) {
        validate(properties, environment.matchesProfiles("prod"));
        return switch (properties.provider()) {
            case LOGGING -> new LoggingEmailSender(properties.logSensitiveContent());
            case SMTP -> new SmtpEmailSender(javaMailSender.getIfAvailable(() -> {
                throw new IllegalStateException("MAIL_PROVIDER=SMTP but no SMTP server is configured (spring.mail.host)");
            }), properties.from(), properties.fromName());
            case BREVO -> new BrevoApiEmailSender(properties);
        };
    }

    static void validate(MailProperties properties, boolean production) {
        if (production && properties.provider() != MailProvider.BREVO) {
            throw new IllegalStateException("MAIL_PROVIDER must be BREVO in production (was "
                    + properties.provider() + "): Render blocks SMTP and the logging provider sends nothing.");
        }
        if (properties.provider() == MailProvider.BREVO) {
            if (isBlank(properties.brevo().apiKey())) {
                throw new IllegalStateException("MAIL_PROVIDER=BREVO requires the BREVO_API_KEY environment variable.");
            }
            if (isBlank(properties.from())) {
                throw new IllegalStateException("MAIL_PROVIDER=BREVO requires MAIL_FROM (a sender verified in Brevo).");
            }
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
