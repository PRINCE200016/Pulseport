package com.pulseport.notification;

/** Email delivery channel (D21). */
public enum MailProvider {
    /** Writes emails to the application log. Local development only. */
    LOGGING,
    /** SMTP via spring.mail.*. Local testing only (e.g. MailHog); blocked on Render. */
    SMTP,
    /** Brevo transactional email HTTPS API. Required in production. */
    BREVO
}
