package com.pulseport.notification;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.nio.charset.StandardCharsets;

/**
 * SMTP delivery via spring.mail.* (MAIL_HOST, MAIL_PORT, ...). For local testing only, e.g. with the
 * MailHog container in docker-compose; Render's free tier blocks outbound SMTP (D21). Plain emails go
 * as simple messages; HTML or attachments (W3) as a multipart message with the text alternative.
 */
@Slf4j
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mailSender;
    private final String from;
    private final String address;

    public SmtpEmailSender(JavaMailSender mailSender, String from, String fromName) {
        this.mailSender = mailSender;
        this.address = from;
        this.from = fromName + " <" + from + ">";
    }

    /** The configured sender, or the message's own display name with the same address (D97). */
    private String from(EmailMessage message) {
        return message.fromName() == null ? from : message.fromName().replaceAll("[<>\"\r\n]", "") + " <" + address + ">";
    }

    @Override
    public void send(EmailMessage message) {
        try {
            if (message.htmlBody() == null && message.attachments().isEmpty()) {
                SimpleMailMessage mail = new SimpleMailMessage();
                mail.setFrom(from(message));
                mail.setTo(message.to());
                mail.setSubject(message.subject());
                mail.setText(message.textBody());
                mailSender.send(mail);
            } else {
                MimeMessage mime = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mime, true, StandardCharsets.UTF_8.name());
                helper.setFrom(from(message));
                helper.setTo(message.to());
                helper.setSubject(message.subject());
                if (message.htmlBody() != null) {
                    helper.setText(message.textBody(), message.htmlBody());
                } else {
                    helper.setText(message.textBody());
                }
                for (EmailMessage.EmailAttachment a : message.attachments()) {
                    helper.addAttachment(a.fileName(), new ByteArrayResource(a.content()), a.contentType());
                }
                mailSender.send(mime);
            }
            log.info("Email '{}' sent over SMTP to {}", message.subject(), BrevoApiEmailSender.mask(message.to()));
        } catch (MailException | MessagingException e) {
            throw new EmailDeliveryException("SMTP delivery failed: " + e.getClass().getSimpleName(), e);
        }
    }
}
