package com.pulseport.member;

import com.pulseport.notification.EmailService;
import com.pulseport.welcome.AfterCommit;
import com.pulseport.welcome.MemberWelcome;
import com.pulseport.welcome.WelcomeKitData;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Emails the member about their registration and the gym's decision, only after it has committed:
 * a "request received" note when they join (W3), the welcome email with the PDF welcome kit when
 * approved (W3), and the reason when rejected.
 */
public final class MemberDecisionEvents {

    private MemberDecisionEvents() {}

    /** A member registered from a branch QR and waits for approval. */
    public record MemberJoined(String email, String fullName, String gymName, String branchName, String logoUrl, String gymCode) {}

    public record MemberApproved(Long memberId, Long membershipId) {}

    public record MemberRejected(String email, String fullName, String gymName, String reason) {}

    @Component
    @RequiredArgsConstructor
    @Slf4j
    public static class EmailListener {

        private final EmailService emailService;
        private final WelcomeKitData welcomeKitData;

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onJoined(MemberJoined event) {
            emailService.sendMemberRequestReceived(event.email(), event.fullName(), event.gymName(), event.branchName(),
                    event.logoUrl(), event.gymCode());
        }

        /**
         * Reads the kit data just before commit, on the approval's own connection, and sends after
         * commit. Never throws: a kit problem must not roll back or fail the approval.
         */
        @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
        public void onApproved(MemberApproved event) {
            try {
                MemberWelcome welcome = welcomeKitData.member(event.memberId(), event.membershipId());
                AfterCommit.run(() -> emailService.sendMemberApproved(welcome));
            } catch (RuntimeException e) {
                log.error("Welcome email for member {} not sent: {}", event.memberId(), e.getMessage());
            }
        }

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onRejected(MemberRejected event) {
            emailService.sendMemberRejected(event.email(), event.fullName(), event.gymName(), event.reason());
        }
    }
}
