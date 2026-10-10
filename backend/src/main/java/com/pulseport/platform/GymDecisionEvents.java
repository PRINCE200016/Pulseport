package com.pulseport.platform;

import com.pulseport.notification.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDate;

/**
 * Events published when the Platform Admin decides on a gym registration, and the listener that
 * emails the owner. Emails go out only after the decision has committed, never for a rolled-back
 * approval.
 */
public final class GymDecisionEvents {

    private GymDecisionEvents() {}

    public record GymApproved(String ownerEmail, String ownerName, String gymName, String gymCode,
                              String planName, LocalDate subscriptionEndDate) {}

    public record GymRejected(String ownerEmail, String ownerName, String gymName, String reason) {}

    @Component
    @RequiredArgsConstructor
    public static class EmailListener {

        private final EmailService emailService;

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onApproved(GymApproved event) {
            emailService.sendGymApproved(event.ownerEmail(), event.ownerName(), event.gymName(), event.gymCode(),
                    event.planName(), event.subscriptionEndDate());
        }

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onRejected(GymRejected event) {
            emailService.sendGymRejected(event.ownerEmail(), event.ownerName(), event.gymName(), event.reason());
        }
    }
}
