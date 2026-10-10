package com.pulseport.notification;

/**
 * A plain-text transactional email.
 *
 * @param sensitive true if the body contains a secret such as a one-time code; such bodies are
 *                  never written to logs outside local development
 */
public record EmailMessage(String to, String subject, String textBody, boolean sensitive) {

    /** Leaves the body out, so logging a message by accident can never print a one-time code. */
    @Override
    public String toString() {
        return "EmailMessage[to=" + BrevoApiEmailSender.mask(to) + ", subject=" + subject
                + ", sensitive=" + sensitive + "]";
    }
}
