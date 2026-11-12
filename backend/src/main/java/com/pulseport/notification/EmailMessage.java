package com.pulseport.notification;

import java.util.List;

/**
 * A transactional email: a plain-text body always, an optional HTML version (W3) and optional
 * attachments such as a PDF welcome kit.
 *
 * @param sensitive true if the body contains a secret such as a one-time code; such bodies are
 *                  never written to logs outside local development
 * @param fromName  the sender's display name for this email (e.g. "Pulsy at Iron Gym", D97); null for the
 *                  configured name. The sender address never changes.
 */
public record EmailMessage(String to, String subject, String textBody, boolean sensitive, String htmlBody,
                           List<EmailAttachment> attachments, String fromName) {

    public EmailMessage {
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
    }

    /** An email from the configured sender name. */
    public EmailMessage(String to, String subject, String textBody, boolean sensitive, String htmlBody,
                        List<EmailAttachment> attachments) {
        this(to, subject, textBody, sensitive, htmlBody, attachments, null);
    }

    /** A plain-text email without attachments. */
    public EmailMessage(String to, String subject, String textBody, boolean sensitive) {
        this(to, subject, textBody, sensitive, null, List.of());
    }

    /** Leaves the bodies out, so logging a message by accident can never print a one-time code. */
    @Override
    public String toString() {
        return "EmailMessage[to=" + BrevoApiEmailSender.mask(to) + ", subject=" + subject
                + ", sensitive=" + sensitive + ", html=" + (htmlBody != null) + ", attachments=" + attachments + "]";
    }

    /** A file sent with the email; its bytes never appear in toString(). */
    public record EmailAttachment(String fileName, String contentType, byte[] content) {

        @Override
        public String toString() {
            return fileName + " (" + content.length + " bytes)";
        }
    }
}
