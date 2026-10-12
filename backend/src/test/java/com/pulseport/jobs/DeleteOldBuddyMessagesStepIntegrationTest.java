package com.pulseport.jobs;

import com.pulseport.auth.User;
import com.pulseport.buddy.AiMessage;
import com.pulseport.buddy.AiMessageRepository;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** M5.3: chat messages older than 30 days are deleted by the daily job; the step is idempotent. */
class DeleteOldBuddyMessagesStepIntegrationTest extends IntegrationTestSupport {

    @Autowired private DeleteOldBuddyMessagesStep step;
    @Autowired private AiMessageRepository messageRepository;

    private AiMessage message(User member, Instant at) {
        return messageRepository.save(AiMessage.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).sender(AiMessage.Sender.MEMBER).content("hi").createdAt(at).build());
    }

    @Test
    void deletesOnlyMessagesOlderThanTheRetention() {
        TenantFixture fx = createTenantFixture();
        User a = fx.gymA().branch1().members().get(0);
        User b = fx.gymB().branch2().members().get(0);
        AiMessage oldA = message(a, Instant.now().minus(Duration.ofDays(31)));
        AiMessage oldB = message(b, Instant.now().minus(Duration.ofDays(45)));
        AiMessage recent = message(a, Instant.now().minus(Duration.ofDays(29)));

        StepResult first = step.run(LocalDate.now());
        assertThat(first.step()).isEqualTo(DeleteOldBuddyMessagesStep.NAME);
        assertThat(first.changed()).isGreaterThanOrEqualTo(2);
        assertThat(first.succeeded()).isTrue();
        assertThat(messageRepository.findById(oldA.getId())).isEmpty();
        assertThat(messageRepository.findById(oldB.getId())).isEmpty();
        assertThat(messageRepository.findById(recent.getId())).isPresent();

        assertThat(step.run(LocalDate.now()).changed()).isZero();
        assertThat(messageRepository.findById(recent.getId())).isPresent();
    }
}
