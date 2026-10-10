package com.pulseport.notification;

import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * SMTP delivery via spring.mail.* (MAIL_HOST, MAIL_PORT, ...). For local testing only, e.g. with the
 * MailHog container in docker-compose; Render's free tier blocks outbound SMTP (D21).
 */
@Slf4j
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mailSender;
    private final String from;

    public SmtpEmailSender(JavaMailSender mailSender, String from, String fromName) {
        this.mailSender = mailSender;
        this.from = fromName + " <" + from + ">";
    }

    @Override
    public void send(EmailMessage message) {
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(from);
        mail.setTo(message.to());
        mail.setSubject(message.subject());
        mail.setText(message.textBody());
        try {
            mailSender.send(mail);
            log.info("Email '{}' sent over SMTP to {}", message.subject(), BrevoApiEmailSender.mask(message.to()));
        } catch (MailException e) {
            throw new EmailDeliveryException("SMTP delivery failed: " + e.getClass().getSimpleName(), e);
        }
    }
}
