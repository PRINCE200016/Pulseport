package com.pulseport.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.pulseport.welcome.EmailHtml;
import com.pulseport.welcome.GymWelcome;
import com.pulseport.welcome.MarketingProperties;
import com.pulseport.welcome.MemberWelcome;
import com.pulseport.welcome.WelcomePdf;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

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
    /** The PulsePort line under every branded email (W3, D44). */
    static final String FOOTER = "Sent with SYNO: Healthier Members. Stronger Gyms. Gym software with Pulsy, an AI workout buddy for every member.";

    private final EmailSender emailSender;
    private final WelcomePdf welcomePdf;
    private final MarketingProperties marketing;

    @Async("mailTaskExecutor")
    public void sendPasswordResetOtp(String toEmail, String otp) {
        deliver(new EmailMessage(toEmail, "SYNO - Password Reset Verification Code", """
                Hello,

                You requested a password reset for your SYNO account.
                Your 6-digit verification code is: %s

                This code expires in 10 minutes.
                If you did not request this, please ignore this email.

                - SYNO Team
                """.formatted(otp), true));
    }

    /** Gym approved (W3): a branded email with the owner's onboarding kit PDF attached. */
    @Async("mailTaskExecutor")
    public void sendGymApproved(GymWelcome w) {
        String text = """
                Hello %s,

                Your gym "%s" has been approved on SYNO. Welcome aboard!

                Gym code: %s
                Plan: %s
                Subscription: %s to %s

                Sign in at %s with the email and password you registered with.
                Your onboarding kit (attached) has a first-week checklist and your branch QR poster.

                Know another gym owner? Share your gym code %s or %s

                - SYNO Team
                """.formatted(w.ownerName(), w.gymName(), w.gymCode(), w.planName(), DATE.format(w.startDate()),
                DATE.format(w.endDate()), w.loginUrl(), w.gymCode(), marketing.referralUrl(w.gymCode()));
        String html = EmailHtml.start(w.gymName() + " is live on SYNO", "SYNO", null)
                .heading("Welcome aboard, " + w.ownerName() + "!")
                .paragraph(w.gymName() + " has been approved and is live on SYNO.")
                .facts(List.of(new String[] {"Gym code", w.gymCode()}, new String[] {"Plan", w.planName()},
                        new String[] {"Subscription", DATE.format(w.startDate()) + " to " + DATE.format(w.endDate())}))
                .paragraph("Your onboarding kit is attached: a first-week checklist, your support contacts and the QR poster "
                        + "for your first branch.")
                .button("Sign in to SYNO", w.loginUrl())
                .small("Know another gym owner? Share your gym code " + w.gymCode() + "; when they register with it, we'll know you sent them.")
                .finish(FOOTER, "Share SYNO", marketing.referralUrl(w.gymCode()));
        deliver(new EmailMessage(w.email(), "Welcome to SYNO - " + w.gymName() + " is approved", text, false, html,
                pdf("syno-onboarding-kit-" + slug(w.gymCode()) + ".pdf", () -> welcomePdf.owner(w))));
    }

    /** Gym registration received (W3): tells the owner what happens next. */
    @Async("mailTaskExecutor")
    public void sendGymRegistrationReceived(String toEmail, String ownerName, String gymName) {
        String text = """
                Hello %s,

                Thank you for registering "%s" on SYNO. We have received your registration.

                What happens next: we review it, contact you about your plan and start date, and email you when your gym
                is approved, with your gym code and an onboarding kit.

                - SYNO Team
                """.formatted(ownerName, gymName);
        String html = EmailHtml.start("We received your registration", "SYNO", null)
                .heading("Thank you, " + ownerName + "!")
                .paragraph("We have received the registration of " + gymName + ".")
                .numbered(List.of("We review your registration.", "We contact you about your plan and start date.",
                        "You get an email with your gym code and onboarding kit, and you can sign in."))
                .finish(FOOTER, "Visit SYNO", marketing.website());
        deliver(new EmailMessage(toEmail, "SYNO - We received your registration", text, false, html, List.of()));
    }

    @Async("mailTaskExecutor")
    public void sendGymRejected(String toEmail, String ownerName, String gymName, String reason) {
        deliver(new EmailMessage(toEmail, "SYNO - Gym registration update", """
                Hello %s,

                Your registration for "%s" was not approved.

                Reason: %s

                If you believe this is a mistake, please contact SYNO support.

                - SYNO Team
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
                ? "Your SYNO password for %s (%s) has been reset by the gym owner.".formatted(gymName, branchName)
                : "You have been added as a Branch Admin of %s (%s) on SYNO.".formatted(gymName, branchName);
        String text = """
                Hello %s,

                %s

                Sign in at: %s
                Email: %s
                Temporary password: %s

                You will be asked to choose a new password when you sign in.
                If you did not expect this email, please contact your gym owner.

                - SYNO Team
                """.formatted(fullName, intro, loginUrl, toEmail, temporaryPassword);
        String html = EmailHtml.start(intro, gymName, null)
                .heading("Hello " + fullName + ",")
                .paragraph(intro)
                .facts(List.of(new String[] {"Sign in at", loginUrl}, new String[] {"Email", toEmail},
                        new String[] {"Temporary password", temporaryPassword}))
                .paragraph("You will be asked to choose a new password when you sign in.")
                .button("Sign in to SYNO", loginUrl)
                .small("If you did not expect this email, please contact your gym owner.")
                .finish(FOOTER, "Visit SYNO", marketing.website());
        // The quick start goes with a new account only; it never contains the password
        List<EmailMessage.EmailAttachment> kit = reset ? List.of()
                : pdf("syno-branch-admin-quick-start.pdf", () -> welcomePdf.branchAdmin(fullName, gymName, branchName, loginUrl, toEmail));
        deliver(new EmailMessage(toEmail, reset ? "SYNO - Your password was reset" : "SYNO - Your Branch Admin account",
                text, true, html, kit));
    }

    /** Member approved (W3): a gym-branded email with the member's welcome kit PDF attached. */
    @Async("mailTaskExecutor")
    public void sendMemberApproved(MemberWelcome w) {
        String text = """
                Hello %s,

                Welcome to %s! Your membership at %s has been approved.

                Member code: %s
                Plan: %s
                Valid: %s to %s

                Sign in at %s with the email and password you registered with.
                Your welcome kit (attached) has your member card and everything you need to get started.

                - %s
                """.formatted(w.fullName(), w.gymName(), w.branchName(), w.memberCode(), w.planName(), DATE.format(w.startDate()),
                DATE.format(w.endDate()), w.loginUrl(), w.gymName());
        EmailHtml html = EmailHtml.start("Your membership is approved", w.gymName(), w.logoUrl())
                .heading("Welcome to the family, " + w.fullName() + "!")
                .paragraph("Your membership at " + w.gymName() + " (" + w.branchName() + ") has been approved.");
        if (w.welcomeMessage() != null) {
            html.quote(w.welcomeMessage());
        }
        html.facts(List.of(new String[] {"Member code", w.memberCode()}, new String[] {"Plan", w.planName()},
                        new String[] {"Valid", DATE.format(w.startDate()) + " to " + DATE.format(w.endDate())}))
                .paragraph("Your welcome kit is attached: your member card with a QR code for the desk, your gym's details and "
                        + "three steps to get started.")
                .button("Open the app", w.loginUrl());
        deliver(new EmailMessage(w.email(), "Welcome to " + w.gymName() + " - your membership is approved", text, false,
                html.finish(FOOTER, "Own a gym? See SYNO", marketing.referralUrl(w.gymCode())),
                pdf("welcome-kit-" + slug(w.memberCode()) + ".pdf", () -> welcomePdf.member(w))));
    }

    /** Member registration received (W3): gym-branded, says the gym will review it. */
    @Async("mailTaskExecutor")
    public void sendMemberRequestReceived(String toEmail, String fullName, String gymName, String branchName, String logoUrl,
                                          String gymCode) {
        String text = """
                Hello %s,

                Thank you for registering at %s (%s). The gym will review your registration; you will get an email as
                soon as it is approved, with your member code and welcome kit.

                - %s
                """.formatted(fullName, gymName, branchName, gymName);
        String html = EmailHtml.start("Registration received", gymName, logoUrl)
                .heading("Thank you, " + fullName + "!")
                .paragraph("We have received your registration at " + gymName + " (" + branchName + ").")
                .paragraph("The gym will review it. As soon as it is approved you will get an email with your member code and "
                        + "your welcome kit.")
                .finish(FOOTER, "Own a gym? See SYNO", marketing.referralUrl(gymCode));
        deliver(new EmailMessage(toEmail, gymName + " - registration received", text, false, html, List.of()));
    }

    @Async("mailTaskExecutor")
    public void sendMemberRejected(String toEmail, String fullName, String gymName, String reason) {
        deliver(new EmailMessage(toEmail, "SYNO - Registration update from " + gymName, """
                Hello %s,

                Your registration at %s was not approved.

                Reason: %s

                Please contact the gym reception if you have questions.

                - SYNO Team
                """.formatted(fullName, gymName, reason), false));
    }

    /**
     * Invitation for a member imported by the gym. Sensitive: the link holds a single-use token
     * that lets the reader set the account's password.
     */
    @Async("mailTaskExecutor")
    public void sendSetPasswordLink(String toEmail, String fullName, String gymName, String memberCode, String link) {
        deliver(new EmailMessage(toEmail, "SYNO - Set your password for " + gymName, """
                Hello %s,

                %s has added you to SYNO. Your member code is %s.

                Set your password here (the link works once and expires in 72 hours):
                %s

                Then sign in with this email address and your new password.

                - SYNO Team
                """.formatted(fullName, gymName, memberCode, link), true));
    }

    /**
     * Invitation for the owner of a gym added by the Platform Admin. Sensitive: the link holds a
     * single-use token that lets the reader set the account's password.
     */
    @Async("mailTaskExecutor")
    public void sendOwnerSetPasswordLink(String toEmail, String fullName, String gymName, String link) {
        deliver(new EmailMessage(toEmail, "SYNO - Set your password for " + gymName, """
                Hello %s,

                SYNO has registered %s for you. Set your password here (the link works once and expires in 72 hours):
                %s

                You can sign in with this email address once the gym is approved; we will email you when it is.

                - SYNO Team
                """.formatted(fullName, gymName, link), true));
    }

    /** The email side of an in-app notification (status changes, reminders). */
    @Async("mailTaskExecutor")
    public void sendNotification(String toEmail, String title, String message) {
        deliver(new EmailMessage(toEmail, "SYNO - " + title, """
                %s

                %s

                - SYNO Team
                """.formatted(title, message), false));
    }

    /**
     * A member's report from Pulsy (D97) with its PDF, from "Pulsy at &lt;gym&gt;". Sent now, not on the mail
     * executor: the report job sends a capped number per run one by one, so its queue is never flooded.
     *
     * @return true when the provider accepted it
     */
    public boolean sendMemberReportNow(String toEmail, String firstName, String gymName, boolean monthly, String lang,
                                       String fileName, byte[] pdf) {
        boolean hi = "hi".equals(lang);
        String subject = hi ? (monthly ? "आपकी मासिक रिपोर्ट Pulsy से" : "आपकी साप्ताहिक रिपोर्ट Pulsy से")
                : (monthly ? "Your monthly report from Pulsy" : "Your weekly report from Pulsy");
        String text = hi ? """
                नमस्ते %s,

                आपकी %s रिपोर्ट संलग्न है: क्या अच्छा रहा, क्या छूटा और आगे के तीन काम।
                यह ईमेल ऐप में बंद कर सकते हैं: Me › Reports।

                - Pulsy, %s
                """.formatted(firstName, monthly ? "मासिक" : "साप्ताहिक", gymName) : """
                Hi %s,

                Your %s report is attached: what went well, what slipped and three things to do next.
                You can turn these emails off in the app: Me › Reports.

                - Pulsy at %s
                """.formatted(firstName, monthly ? "monthly" : "weekly", gymName);
        try {
            emailSender.send(new EmailMessage(toEmail, subject, text, false, null,
                    List.of(new EmailMessage.EmailAttachment(fileName, "application/pdf", pdf)), "Pulsy at " + gymName));
            return true;
        } catch (RuntimeException e) {
            log.error("Email '{}' was not delivered: {}", subject, e.getMessage());
            return false;
        }
    }

    /** The owner's monthly report (D84) with its PDF; English or Hindi per the owner's language. */
    @Async("mailTaskExecutor")
    public void sendMonthlyReport(String toEmail, String ownerName, String gymName, String monthLabel, String lang, String fileName,
                                  byte[] pdf) {
        boolean hi = "hi".equals(lang);
        String subject = hi ? "SYNO - " + gymName + " की मासिक रिपोर्ट: " + monthLabel : "SYNO - " + gymName + " monthly report: " + monthLabel;
        String text = hi ? """
                नमस्ते %s,

                %s के लिए %s की मासिक रिपोर्ट संलग्न है: वसूली, खर्च, नए सदस्य, रिन्यूअल और हाज़िरी।

                यह ईमेल सेटिंग्स में बंद कर सकते हैं।

                - SYNO टीम
                """.formatted(ownerName, monthLabel, gymName) : """
                Hello %s,

                The monthly report of %s for %s is attached: money collected, expenses, new members, renewals and attendance.

                You can turn this email off in Settings.

                - SYNO Team
                """.formatted(ownerName, gymName, monthLabel);
        deliver(new EmailMessage(toEmail, subject, text, false, null,
                List.of(new EmailMessage.EmailAttachment(fileName, "application/pdf", pdf))));
    }

    /** A PDF attachment, or none when it cannot be built: the email still goes out (W3). */
    private List<EmailMessage.EmailAttachment> pdf(String fileName, Supplier<byte[]> build) {
        try {
            return List.of(new EmailMessage.EmailAttachment(fileName, "application/pdf", build.get()));
        } catch (RuntimeException e) {
            log.error("Welcome kit {} could not be built; sending the email without it: {}", fileName, e.getMessage());
            return List.of();
        }
    }

    private static String slug(String code) {
        return code == null ? "syno" : code.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", "");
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
