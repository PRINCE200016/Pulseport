package com.pulseport.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Transactional email content. Every method runs on the bounded mail executor, so callers never
 * wait for the provider, and delivery failures are logged, never propagated (the forgot-password
 * response must not reveal whether an email exists). Delivery itself is done by the configured
 * {@link EmailSender} (D21).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    private final EmailSender emailSender;

    @Async("mailTaskExecutor")
    public void sendPasswordResetOtp(String toEmail, String otp) {
        deliver(new EmailMessage(toEmail, "PulsePort - Password Reset Verification Code", """
                Hello,

                You requested a password reset for your PulsePort account.
                Your 6-digit verification code is: %s

                This code expires in 10 minutes.
                If you did not request this, please ignore this email.

                - PulsePort Team
                """.formatted(otp), true));
    }

    @Async("mailTaskExecutor")
    public void sendGymApproved(String toEmail, String ownerName, String gymName, String gymCode,
                                String planName, LocalDate subscriptionEndDate) {
        deliver(new EmailMessage(toEmail, "PulsePort - Your gym has been approved", """
                Hello %s,

                Your gym "%s" has been approved on PulsePort.

                Gym ID: %s
                Plan: %s
                Subscription valid until: %s

                You can now log in with the email and password you registered with.

                - PulsePort Team
                """.formatted(ownerName, gymName, gymCode, planName, DATE.format(subscriptionEndDate)), false));
    }

    @Async("mailTaskExecutor")
    public void sendGymRejected(String toEmail, String ownerName, String gymName, String reason) {
        deliver(new EmailMessage(toEmail, "PulsePort - Gym registration update", """
                Hello %s,

                Your registration for "%s" was not approved.

                Reason: %s

                If you believe this is a mistake, please contact PulsePort support.

                - PulsePort Team
                """.formatted(ownerName, gymName, reason), false));
    }

    /**
     * Sign-in details for a Branch Admin created or reset by the Gym Owner. Sensitive: the body
     * holds a temporary password, so it is never logged outside local development.
     */
    @Async("mailTaskExecutor")
    public void sendBranchAdminCredentials(String toEmail, String fullName, String gymName, String branchName,
                                           String loginUrl, String temporaryPassword, boolean reset) {
        String intro = reset
                ? "Your PulsePort password for %s (%s) has been reset by the gym owner.".formatted(gymName, branchName)
                : "You have been added as a Branch Admin of %s (%s) on PulsePort.".formatted(gymName, branchName);
        deliver(new EmailMessage(toEmail, reset ? "PulsePort - Your password was reset" : "PulsePort - Your Branch Admin account", """
                Hello %s,

                %s

                Sign in at: %s
                Email: %s
                Temporary password: %s

                You will be asked to choose a new password when you sign in.
                If you did not expect this email, please contact your gym owner.

                - PulsePort Team
                """.formatted(fullName, intro, loginUrl, toEmail, temporaryPassword), true));
    }

    @Async("mailTaskExecutor")
    public void sendMemberApproved(String toEmail, String fullName, String gymName, String branchName, String memberCode,
                                   String planName, LocalDate membershipEndDate, String loginUrl) {
        deliver(new EmailMessage(toEmail, "PulsePort - Welcome to " + gymName, """
                Hello %s,

                Your membership at %s (%s) has been approved.

                Member code: %s
                Plan: %s
                Valid until: %s

                Sign in at %s with the email and password you registered with.

                - PulsePort Team
                """.formatted(fullName, gymName, branchName, memberCode, planName, DATE.format(membershipEndDate), loginUrl),
                false));
    }

    @Async("mailTaskExecutor")
    public void sendMemberRejected(String toEmail, String fullName, String gymName, String reason) {
        deliver(new EmailMessage(toEmail, "PulsePort - Registration update from " + gymName, """
                Hello %s,

                Your registration at %s was not approved.

                Reason: %s

                Please contact the gym reception if you have questions.

                - PulsePort Team
                """.formatted(fullName, gymName, reason), false));
    }

    /**
     * Invitation for a member imported by the gym. Sensitive: the link holds a single-use token
     * that lets the reader set the account's password.
     */
    @Async("mailTaskExecutor")
    public void sendSetPasswordLink(String toEmail, String fullName, String gymName, String memberCode, String link) {
        deliver(new EmailMessage(toEmail, "PulsePort - Set your password for " + gymName, """
                Hello %s,

                %s has added you to PulsePort. Your member code is %s.

                Set your password here (the link works once and expires in 72 hours):
                %s

                Then sign in with this email address and your new password.

                - PulsePort Team
                """.formatted(fullName, gymName, memberCode, link), true));
    }

    /**
     * Invitation for the owner of a gym added by the Platform Admin. Sensitive: the link holds a
     * single-use token that lets the reader set the account's password.
     */
    @Async("mailTaskExecutor")
    public void sendOwnerSetPasswordLink(String toEmail, String fullName, String gymName, String link) {
        deliver(new EmailMessage(toEmail, "PulsePort - Set your password for " + gymName, """
                Hello %s,

                PulsePort has registered %s for you. Set your password here (the link works once and expires in 72 hours):
                %s

                You can sign in with this email address once the gym is approved; we will email you when it is.

                - PulsePort Team
                """.formatted(fullName, gymName, link), true));
    }

    /** The email side of an in-app notification (status changes, reminders). */
    @Async("mailTaskExecutor")
    public void sendNotification(String toEmail, String title, String message) {
        deliver(new EmailMessage(toEmail, "PulsePort - " + title, """
                %s

                %s

                - PulsePort Team
                """.formatted(title, message), false));
    }

    private void deliver(EmailMessage message) {
        try {
            emailSender.send(message);
        } catch (RuntimeException e) {
            // Message only: provider exceptions never carry the body, and the stack adds nothing here.
            log.error("Email '{}' was not delivered: {}", message.subject(), e.getMessage());
        }
    }
}
