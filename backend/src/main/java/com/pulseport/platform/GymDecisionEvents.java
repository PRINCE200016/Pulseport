package com.pulseport.platform;

import com.pulseport.notification.EmailService;
import com.pulseport.welcome.AfterCommit;
import com.pulseport.welcome.GymWelcome;
import com.pulseport.welcome.WelcomeKitData;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Events about gym registrations and the Platform Admin's decisions, and the listener that emails
 * the owner. Emails go out only after the change has committed, never for a rolled-back approval:
 * "registration received" (W3), "welcome to PulsePort" with the onboarding kit PDF (W3), rejection.
 */
public final class GymDecisionEvents {

    private GymDecisionEvents() {}

    /** A gym registered itself through the platform QR and waits for approval. */
    public record GymRegistered(String ownerEmail, String ownerName, String gymName) {}

    public record GymApproved(Long gymId, Long subscriptionId) {}

    public record GymRejected(String ownerEmail, String ownerName, String gymName, String reason) {}

    @Component
    @RequiredArgsConstructor
    @Slf4j
    public static class EmailListener {

        private final EmailService emailService;
        private final WelcomeKitData welcomeKitData;

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onRegistered(GymRegistered event) {
            emailService.sendGymRegistrationReceived(event.ownerEmail(), event.ownerName(), event.gymName());
        }

        /**
         * Reads the kit data just before commit, on the approval's own connection, and sends after
         * commit. Never throws: a kit problem must not roll back or fail the approval.
         */
        @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
        public void onApproved(GymApproved event) {
            try {
                GymWelcome welcome = welcomeKitData.gym(event.gymId(), event.subscriptionId());
                AfterCommit.run(() -> emailService.sendGymApproved(welcome));
            } catch (RuntimeException e) {
                log.error("Welcome email for gym {} not sent: {}", event.gymId(), e.getMessage());
            }
        }

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onRejected(GymRejected event) {
            emailService.sendGymRejected(event.ownerEmail(), event.ownerName(), event.gymName(), event.reason());
        }
    }
}
