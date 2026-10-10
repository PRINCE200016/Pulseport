package com.pulseport.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
@Slf4j
public class EmailService {

    private final JavaMailSender mailSender;
    private final Environment environment;

    @Value("${app.mail.from:noreply@pulseport.com}")
    private String fromEmail;

    @Value("${spring.mail.host:}")
    private String configuredMailHost;

    @Autowired
    public EmailService(@Autowired(required = false) JavaMailSender mailSender, Environment environment) {
        this.mailSender = mailSender;
        this.environment = environment;
    }

    @org.springframework.scheduling.annotation.Async("mailTaskExecutor")
    public void sendPasswordResetOtp(String toEmail, String otp) {
        boolean isDevOrTest = isDevOrTestProfile();
        boolean hasMailHostEnv = System.getenv("MAIL_HOST") != null && !System.getenv("MAIL_HOST").isBlank();

        if (isDevOrTest && !hasMailHostEnv) {
            log.info("[DEV/TEST] Password reset OTP for {}: {}", toEmail, otp);
            return;
        }

        if (mailSender == null) {
            log.warn("JavaMailSender is not configured; skipping email dispatch for {}", toEmail);
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromEmail);
        message.setTo(toEmail);
        message.setSubject("PulsePort - Password Reset Verification Code");
        message.setText("""
                Hello,

                You requested a password reset for your PulsePort account.
                Your 6-digit verification code is: %s

                This code expires in 10 minutes.
                If you did not request this, please ignore this email.

                - PulsePort Team
                """.formatted(otp));

        // Runs on the mail executor, so nothing can be returned to the HTTP caller: log and move on.
        try {
            mailSender.send(message);
        } catch (Exception e) {
            log.error("Failed to send password reset email to {}", toEmail, e);
            if (isDevOrTest) {
                log.info("[DEV/TEST FALLBACK] Password reset OTP for {}: {}", toEmail, otp);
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
