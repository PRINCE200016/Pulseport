package com.pulseport.gym;

import com.pulseport.notification.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Emails a Branch Admin their temporary password only after the account change has committed, so
 * a rolled-back create or reset never sends a password that does not work.
 */
public final class BranchAdminCredentialsEvents {

    private BranchAdminCredentialsEvents() {}

    /** The temporary password lives only in this event and the email; it is never logged or audited. */
    public record CredentialsIssued(String email, String fullName, String gymName, String branchName,
                                    String temporaryPassword, boolean reset) {

        @Override
        public String toString() {
            return "CredentialsIssued[reset=" + reset + "]";
        }
    }

    @Component
    @RequiredArgsConstructor
    public static class EmailListener {

        private final EmailService emailService;

        @Value("${app.public-base-url}")
        private String publicBaseUrl;

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onCredentialsIssued(CredentialsIssued event) {
            String base = publicBaseUrl.endsWith("/") ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1) : publicBaseUrl;
            emailService.sendBranchAdminCredentials(event.email(), event.fullName(), event.gymName(), event.branchName(),
                    base + "/login", event.temporaryPassword(), event.reset());
        }
    }
}
