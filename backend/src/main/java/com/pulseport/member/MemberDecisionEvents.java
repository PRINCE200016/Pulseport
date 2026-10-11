package com.pulseport.member;

import com.pulseport.common.PublicUrls;
import com.pulseport.notification.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDate;

/** Emails the member about an approval or rejection, only after the decision has committed. */
public final class MemberDecisionEvents {

    private MemberDecisionEvents() {}

    public record MemberApproved(String email, String fullName, String gymName, String branchName, String memberCode,
                                 String planName, LocalDate membershipEndDate) {}

    public record MemberRejected(String email, String fullName, String gymName, String reason) {}

    @Component
    @RequiredArgsConstructor
    public static class EmailListener {

        private final EmailService emailService;
        private final PublicUrls publicUrls;

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onApproved(MemberApproved event) {
            emailService.sendMemberApproved(event.email(), event.fullName(), event.gymName(), event.branchName(),
                    event.memberCode(), event.planName(), event.membershipEndDate(), publicUrls.login());
        }

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onRejected(MemberRejected event) {
            emailService.sendMemberRejected(event.email(), event.fullName(), event.gymName(), event.reason());
        }
    }
}
