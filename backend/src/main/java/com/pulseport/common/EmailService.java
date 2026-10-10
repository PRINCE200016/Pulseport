package com.pulseport.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Locale;

/**
 * Transactional email. Every public method runs on the bounded mail executor, so callers never
 * wait for SMTP and failures are logged, never propagated. In dev/test without MAIL_HOST the
 * message is written to the log instead of being sent.
 */
@Service
@Slf4j
public class EmailService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    private final JavaMailSender mailSender;
    private final Environment environment;

    @Value("${app.mail.from:noreply@pulseport.com}")
    private String fromEmail;

    @Autowired
    public EmailService(@Autowired(required = false) JavaMailSender mailSender, Environment environment) {
        this.mailSender = mailSender;
        this.environment = environment;
    }

    @Async("mailTaskExecutor")
    public void sendPasswordResetOtp(String toEmail, String otp) {
        deliver(toEmail, "PulsePort - Password Reset Verification Code", """
                Hello,

                You requested a password reset for your PulsePort account.
                Your 6-digit verification code is: %s

                This code expires in 10 minutes.
                If you did not request this, please ignore this email.

                - PulsePort Team
                """.formatted(otp));
    }

    @Async("mailTaskExecutor")
    public void sendGymApproved(String toEmail, String ownerName, String gymName, String gymCode,
                                String planName, LocalDate subscriptionEndDate) {
        deliver(toEmail, "PulsePort - Your gym has been approved", """
                Hello %s,

                Your gym "%s" has been approved on PulsePort.

                Gym ID: %s
                Plan: %s
                Subscription valid until: %s

                You can now log in with the email and password you registered with.

                - PulsePort Team
                """.formatted(ownerName, gymName, gymCode, planName, DATE.format(subscriptionEndDate)));
    }

    @Async("mailTaskExecutor")
    public void sendGymRejected(String toEmail, String ownerName, String gymName, String reason) {
        deliver(toEmail, "PulsePort - Gym registration update", """
                Hello %s,

                Your registration for "%s" was not approved.

                Reason: %s

                If you believe this is a mistake, please contact PulsePort support.

                - PulsePort Team
                """.formatted(ownerName, gymName, reason));
    }

    private void deliver(String toEmail, String subject, String body) {
        boolean devOrTest = isDevOrTestProfile();
        boolean hasMailHostEnv = System.getenv("MAIL_HOST") != null && !System.getenv("MAIL_HOST").isBlank();

        if (devOrTest && !hasMailHostEnv) {
            log.info("[DEV/TEST] Email to {}: {}\n{}", toEmail, subject, body);
            return;
        }
        if (mailSender == null) {
            log.warn("JavaMailSender is not configured; skipping email '{}' to {}", subject, toEmail);
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromEmail);
        message.setTo(toEmail);
        message.setSubject(subject);
        message.setText(body);

        try {
            mailSender.send(message);
        } catch (Exception e) {
            log.error("Failed to send email '{}' to {}", subject, toEmail, e);
            if (devOrTest) {
                log.info("[DEV/TEST FALLBACK] Email to {}: {}\n{}", toEmail, subject, body);
            }
        }
    }

    private boolean isDevOrTestProfile() {
        if (environment == null) {
            return true;
        }
        return Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> "dev".equalsIgnoreCase(p) || "test".equalsIgnoreCase(p));
    }
}
