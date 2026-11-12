package com.pulseport.jobs;

import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.GymSubscriptionService;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.platform.dto.RecordSubscriptionRequest;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Daily subscription engine (M1.4) against PostgreSQL with fixed run dates. The database is shared
 * by all integration tests, so every test uses its own run date and asserts only on its own gyms.
 */
class SubscriptionEngineIntegrationTest extends IntegrationTestSupport {

    @Autowired private DailyJobService dailyJobService;
    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private JobRunRepository jobRunRepository;
    @Autowired private GymSubscriptionService gymSubscriptionService;

    private SubscriptionPlan plan;
    private LocalDate day;

    @BeforeEach
    void setUp() {
        plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(5).build());
        day = LocalDate.of(2060, 1, 1).plusDays(ThreadLocalRandom.current().nextInt(0, 20_000));
    }

    @Test
    @DisplayName("boundary dates: end date and grace end date are inclusive; long-lapsed gyms reach BLOCKED in one run")
    void transitionsOnBoundaryDates() {
        Gym endedYesterday = gym(GymStatus.ACTIVE, day.minusDays(1));
        Gym endsToday = gym(GymStatus.ACTIVE, day);
        Gym graceEndedYesterday = gym(GymStatus.GRACE, day.minusDays(8));
        Gym graceEndsToday = gym(GymStatus.GRACE, day.minusDays(7));
        Gym lapsedLongAgo = gym(GymStatus.ACTIVE, day.minusDays(30));
        Gym onHold = gym(GymStatus.ON_HOLD, day.minusDays(30));
        Gym renewedEarly = gym(GymStatus.ACTIVE, day.minusDays(1));
        subscription(renewedEarly, day, day.plusDays(29));
        Gym neverSubscribed = createGym(GymStatus.ACTIVE);

        DailyJobService.DailyJobResult result = dailyJobService.runDailyJob(day);

        assertThat(result.status()).isEqualTo(JobRunStatus.SUCCESS);
        assertThat(result.alreadyRan()).isFalse();
        assertThat(result.steps()).extracting(StepResult::step).containsExactly(
                StartGracePeriodStep.NAME, BlockAfterGraceStep.NAME, ExpireSubscriptionsStep.NAME,
                "SUBSCRIPTION_EXPIRY_REMINDERS", "MEMBERSHIPS_EXPIRED", "MEMBERSHIP_EXPIRY_REMINDERS", AutoCheckOutStep.NAME,
                "TRIAL_ENDED_REMINDERS", "STREAKS_RESET", "INACTIVITY_NUDGES", DeleteOldBuddyMessagesStep.NAME, "EXPIRED_ANNOUNCEMENTS_DELETED", HardDeleteGymsStep.NAME,
                DeleteExpiredTokensStep.NAME, "MONTHLY_REPORTS", "MEMBER_REPORTS");

        assertStatus(endedYesterday, GymStatus.GRACE);
        assertStatus(endsToday, GymStatus.ACTIVE);
        assertStatus(graceEndedYesterday, GymStatus.BLOCKED);
        assertStatus(graceEndsToday, GymStatus.GRACE);
        assertStatus(lapsedLongAgo, GymStatus.BLOCKED);
        assertStatus(onHold, GymStatus.ON_HOLD);
        assertStatus(renewedEarly, GymStatus.ACTIVE);
        assertStatus(neverSubscribed, GymStatus.ACTIVE);

        // A subscription stays ACTIVE through its grace period and expires afterwards.
        assertThat(subscriptionStatuses(endedYesterday)).containsExactly(SubscriptionStatus.ACTIVE);
        assertThat(subscriptionStatuses(graceEndsToday)).containsExactly(SubscriptionStatus.ACTIVE);
        assertThat(subscriptionStatuses(graceEndedYesterday)).containsExactly(SubscriptionStatus.EXPIRED);
        assertThat(subscriptionStatuses(lapsedLongAgo)).containsExactly(SubscriptionStatus.EXPIRED);
        assertThat(subscriptionStatuses(onHold)).containsExactly(SubscriptionStatus.EXPIRED);

        // Status changes are audited as SYSTEM, and the status cache sees them immediately.
        List<AuditLog> audit = gymAudit(lapsedLongAgo);
        assertThat(audit).extracting(AuditLog::getAction).containsExactly("GYM_GRACE_STARTED", "GYM_AUTO_BLOCKED");
        assertThat(audit).allSatisfy(row -> {
            assertThat(row.getActorRole()).isEqualTo(AuditLog.SYSTEM_ACTOR);
            assertThat(row.getActorUserId()).isNull();
        });
        assertThat(audit.get(1).getDetails()).containsEntry("reason", "Grace period ended without renewal; blocked on " + day);
        assertThat(gymStatusCache.getStatus(graceEndedYesterday.getId())).isEqualTo("BLOCKED");

        // ACTIVE gyms without any subscription are left alone but reported (newest first) and audited once.
        StepResult graceStep = step(result, StartGracePeriodStep.NAME);
        assertThat(graceStep.warnings()).isGreaterThanOrEqualTo(1);
        assertThat(graceStep.warningGymIds()).contains(neverSubscribed.getId()).hasSizeLessThanOrEqualTo(100);
        AuditLog warningRow = auditLogRepository.findAll().stream()
                .filter(a -> a.getAction().equals("GYMS_WITHOUT_SUBSCRIPTION"))
                .filter(a -> day.toString().equals(a.getDetails().get("runDate")))
                .collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), rows -> {
                    assertThat(rows).as("one warning audit row for this run").hasSize(1);
                    return rows.get(0);
                }));
        assertThat(warningRow.getActorRole()).isEqualTo(AuditLog.SYSTEM_ACTOR);
        assertThat(((Number) warningRow.getDetails().get("count")).intValue()).isEqualTo(graceStep.warnings());
        assertThat((List<?>) warningRow.getDetails().get("gymIds")).extracting(id -> ((Number) id).longValue())
                .contains(neverSubscribed.getId());

        assertThat(step(result, StartGracePeriodStep.NAME).changed()).isGreaterThanOrEqualTo(2);
        assertThat(step(result, BlockAfterGraceStep.NAME).changed()).isGreaterThanOrEqualTo(2);
        assertThat(step(result, ExpireSubscriptionsStep.NAME).changed()).isGreaterThanOrEqualTo(3);
    }

    @Test
    @DisplayName("running the job twice on the same date changes nothing the second time")
    void secondRunChangesNothing() {
        Gym lapsed = gym(GymStatus.ACTIVE, day.minusDays(30));

        DailyJobService.DailyJobResult first = dailyJobService.runDailyJob(day);
        List<AuditLog> auditAfterFirst = gymAudit(lapsed);
        DailyJobService.DailyJobResult second = dailyJobService.runDailyJob(day);

        assertThat(second.alreadyRan()).isTrue();
        assertThat(second.id()).isEqualTo(first.id());
        assertThat(second.status()).isEqualTo(JobRunStatus.SUCCESS);
        assertThat(second.steps()).isEqualTo(first.steps());
        assertThat(gymAudit(lapsed)).hasSameSizeAs(auditAfterFirst);
        assertStatus(lapsed, GymStatus.BLOCKED);
        assertThat(jobRunRepository.findAll()).filteredOn(r -> r.getRunDate().equals(day)).hasSize(1);
    }

    @Test
    @DisplayName("a renewal recorded on the last grace day prevents blocking the next day")
    void renewalOnLastGraceDayPreventsBlocking() {
        LocalDate lastGraceDay = day.minusDays(1);
        Gym renewed = gym(GymStatus.GRACE, lastGraceDay.minusDays(7));
        Gym notRenewed = gym(GymStatus.GRACE, lastGraceDay.minusDays(7));
        User admin = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);

        // On the last grace day the default start is the day after the old end date (continuous coverage).
        TenantContext.set(admin.getId(), Role.PLATFORM_ADMIN, null, null);
        try {
            gymSubscriptionService.record(renewed.getId(), new RecordSubscriptionRequest(
                    plan.getId(), lastGraceDay.minusDays(6), new BigDecimal("999.00"), null));
        } finally {
            TenantContext.clear();
        }
        assertStatus(renewed, GymStatus.ACTIVE);

        dailyJobService.runDailyJob(day);

        assertStatus(renewed, GymStatus.ACTIVE);
        assertStatus(notRenewed, GymStatus.BLOCKED);
        assertThat(subscriptionStatuses(renewed)).containsExactlyInAnyOrder(
                SubscriptionStatus.EXPIRED, SubscriptionStatus.ACTIVE);
    }

    @Test
    @DisplayName("two simultaneous triggers for the same date run the job only once")
    void concurrentTriggersRunOnce() throws Exception {
        Gym lapsed = gym(GymStatus.ACTIVE, day.minusDays(1));
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<DailyJobService.DailyJobResult>> futures = pool.invokeAll(List.<Callable<DailyJobService.DailyJobResult>>of(
                    () -> dailyJobService.runDailyJob(day), () -> dailyJobService.runDailyJob(day)));
            long executed = 0;
            for (Future<DailyJobService.DailyJobResult> f : futures) {
                if (!f.get().alreadyRan()) {
                    executed++;
                }
            }
            assertThat(executed).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(gymAudit(lapsed)).extracting(AuditLog::getAction).containsExactly("GYM_GRACE_STARTED");
    }

    // ── helpers ───────────────────────────────────────────────────────────────────

    /** Gym with one ACTIVE monthly subscription ending on endDate, grace 7 days. */
    private Gym gym(GymStatus status, LocalDate endDate) {
        Gym gym = createGym(status);
        subscription(gym, endDate.minusMonths(1).plusDays(1), endDate);
        return gym;
    }

    private void subscription(Gym gym, LocalDate start, LocalDate end) {
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(start).endDate(end).graceEndDate(end.plusDays(7)).status(SubscriptionStatus.ACTIVE).build());
    }

    private void assertStatus(Gym gym, GymStatus expected) {
        assertThat(gymRepository.findById(gym.getId()).orElseThrow().getStatus())
                .as("status of gym %d", gym.getId()).isEqualTo(expected);
    }

    private List<SubscriptionStatus> subscriptionStatuses(Gym gym) {
        return gymSubscriptionRepository.findByGymIdOrderByStartDateDescIdDesc(gym.getId()).stream()
                .map(GymSubscription::getStatus).toList();
    }

    private List<AuditLog> gymAudit(Gym gym) {
        return auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("GYM", gym.getId());
    }

    private static StepResult step(DailyJobService.DailyJobResult result, String name) {
        return result.steps().stream().filter(s -> s.step().equals(name)).findFirst().orElseThrow();
    }
}
