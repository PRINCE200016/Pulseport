package com.pulseport.jobs;

import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A step that fails sits between the grace and block steps. Its failure must not roll back or stop
 * the other steps, the run must be recorded as PARTIAL_FAILURE, and the date must be retryable.
 */
@Import(DailyJobPartialFailureIntegrationTest.FailingStep.class)
class DailyJobPartialFailureIntegrationTest extends IntegrationTestSupport {

    @Autowired private DailyJobService dailyJobService;
    @Autowired private FailingStep failingStep;
    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private JobRunRepository jobRunRepository;

    @Test
    @DisplayName("failing step: other steps still commit, run is PARTIAL_FAILURE, retry the same day completes it")
    void partialFailureAndRetry() {
        LocalDate day = LocalDate.of(2060, 1, 1).plusDays(ThreadLocalRandom.current().nextInt(0, 20_000));
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).build());
        Gym lapsed = createGym(GymStatus.ACTIVE);
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(lapsed.getId()).planId(plan.getId())
                .startDate(day.minusDays(60)).endDate(day.minusDays(30)).graceEndDate(day.minusDays(23))
                .status(SubscriptionStatus.ACTIVE).build());

        failingStep.fail.set(true);
        DailyJobService.DailyJobResult first = dailyJobService.runDailyJob(day);

        assertThat(first.status()).isEqualTo(JobRunStatus.PARTIAL_FAILURE);
        assertThat(first.steps()).extracting(StepResult::step).containsExactly(
                StartGracePeriodStep.NAME, FailingStep.NAME, BlockAfterGraceStep.NAME, ExpireSubscriptionsStep.NAME,
                "SUBSCRIPTION_EXPIRY_REMINDERS", "MEMBERSHIPS_EXPIRED", "MEMBERSHIP_EXPIRY_REMINDERS", AutoCheckOutStep.NAME,
                "TRIAL_ENDED_REMINDERS", "STREAKS_RESET", "INACTIVITY_NUDGES", DeleteOldBuddyMessagesStep.NAME, "EXPIRED_ANNOUNCEMENTS_DELETED", HardDeleteGymsStep.NAME,
                DeleteExpiredTokensStep.NAME, "MONTHLY_REPORTS", "MEMBER_REPORTS");
        StepResult failed = first.steps().get(1);
        assertThat(failed.failed()).isEqualTo(1);
        assertThat(failed.errors()).singleElement().asString().contains("simulated outage");
        // Steps before and after the failure committed their work.
        assertThat(gymRepository.findById(lapsed.getId()).orElseThrow().getStatus()).isEqualTo(GymStatus.BLOCKED);
        assertThat(jobRunRepository.findById(first.id()).orElseThrow().getStatus()).isEqualTo(JobRunStatus.PARTIAL_FAILURE);

        // A PARTIAL_FAILURE date is retried; the steps that already succeeded find nothing more to do.
        failingStep.fail.set(false);
        DailyJobService.DailyJobResult retry = dailyJobService.runDailyJob(day);
        assertThat(retry.alreadyRan()).isFalse();
        assertThat(retry.id()).isEqualTo(first.id());
        assertThat(retry.status()).isEqualTo(JobRunStatus.SUCCESS);

        assertThat(dailyJobService.runDailyJob(day).alreadyRan()).isTrue();
    }

    @TestConfiguration
    static class FailingStep implements DailyJobStep {

        static final String NAME = "TEST_FAILING_STEP";
        final AtomicBoolean fail = new AtomicBoolean(false);

        @Override
        public String name() {
            return NAME;
        }

        @Override
        public int order() {
            return 150;
        }

        @Override
        public StepResult run(LocalDate today) {
            if (fail.get()) {
                throw new IllegalStateException("simulated outage");
            }
            return new StepResult(NAME, 0, 0, 0, 0, java.util.List.of());
        }
    }
}
