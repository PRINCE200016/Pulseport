package com.pulseport.member.importing;

import com.pulseport.common.PublicUrls;
import com.pulseport.notification.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/**
 * Sends imported members their set-password links after the import has committed. Each email is
 * queued on the bounded mail executor, so a large import does not hold the request.
 */
public final class MemberImportEvents {

    private MemberImportEvents() {}

    /** The raw set-password token lives only here and in the email; never logged or audited. */
    public record Invite(String email, String fullName, String memberCode, String setPasswordToken) {

        @Override
        public String toString() {
            return "Invite[memberCode=" + memberCode + "]";
        }
    }

    public record MembersImported(String gymName, List<Invite> invites) {}

    @Component
    @RequiredArgsConstructor
    public static class EmailListener {

        private final EmailService emailService;
        private final PublicUrls publicUrls;

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onImported(MembersImported event) {
            for (Invite invite : event.invites()) {
                emailService.sendSetPasswordLink(invite.email(), invite.fullName(), event.gymName(), invite.memberCode(),
                        publicUrls.setPassword(invite.setPasswordToken()));
            }
        }
    }
}
