package com.pulseport.notification;

import lombok.extern.slf4j.Slf4j;

/**
 * Writes emails to the application log instead of sending them (local development). Bodies that
 * contain a one-time code are only printed when {@code pulseport.mail.log-sensitive-content} is
 * true, which is set in the dev profile only. Production refuses this sender (D21).
 */
@Slf4j
public class LoggingEmailSender implements EmailSender {

    static final String HIDDEN_BODY = "[body hidden: contains a one-time code]";

    private final boolean logSensitiveContent;

    public LoggingEmailSender(boolean logSensitiveContent) {
        this.logSensitiveContent = logSensitiveContent;
    }

    @Override
    public void send(EmailMessage message) {
        String body = message.sensitive() && !logSensitiveContent ? HIDDEN_BODY : message.textBody();
        log.info("[EMAIL NOT SENT - logging provider] to={} subject={} html={} attachments={}\n{}", message.to(),
                message.subject(), message.htmlBody() != null, message.attachments(), body);
    }
}
