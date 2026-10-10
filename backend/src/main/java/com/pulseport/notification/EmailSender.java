package com.pulseport.notification;

/**
 * Delivers transactional email. The implementation is chosen by {@code pulseport.mail.provider}
 * (D21): LOGGING for local development, SMTP for local testing against a mail catcher, BREVO
 * (HTTPS API) for staging and production, where Render blocks outbound SMTP ports.
 */
public interface EmailSender {

    /** @throws EmailDeliveryException if the message could not be delivered */
    void send(EmailMessage message);
}
