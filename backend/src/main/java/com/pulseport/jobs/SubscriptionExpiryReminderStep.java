package com.pulseport.jobs;

import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import java.sql.Date;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Reminds gym owners 15, 7 and 1 day(s) before their PulsePort coverage ends (spec Appendix C,
 * email and in-app). The key includes the paid-until date, so a renewal starts a fresh set; a day
 * the job did not run is caught up by the next threshold, still only once.
 */
@Component
class SubscriptionExpiryReminderStep extends PerItemStep<SubscriptionExpiryReminderStep.Due> {

    static final int[] THRESHOLDS = {1, 7, 15};

    record Due(Long gymId, LocalDate paidUntil) {}

    private final GymSubscriptionRepository gymSubscriptionRepository;
    private final GymRepository gymRepository;
    private final NotificationService notificationService;

    SubscriptionExpiryReminderStep(PlatformTransactionManager transactionManager, GymSubscriptionRepository gymSubscriptionRepository,
                                   GymRepository gymRepository, NotificationService notificationService) {
        super(transactionManager);
        this.gymSubscriptionRepository = gymSubscriptionRepository;
        this.gymRepository = gymRepository;
        this.notificationService = notificationService;
    }

    @Override
    public String name() {
        return "SUBSCRIPTION_EXPIRY_REMINDERS";
    }

    @Override
    public int order() {
        return 400;
    }

    @Override
    protected List<Due> candidates(LocalDate today) {
        return gymSubscriptionRepository.findPaidUntilBetween(today.plusDays(1), today.plusDays(THRESHOLDS[THRESHOLDS.length - 1]))
                .stream().map(row -> new Due(((Number) row[0]).longValue(), toLocalDate(row[1]))).toList();
    }

    /** Native DATE columns arrive as java.sql.Date or LocalDate depending on the driver mapping. */
    private static LocalDate toLocalDate(Object value) {
        return value instanceof LocalDate date ? date : ((Date) value).toLocalDate();
    }

    @Override
    protected boolean process(Due due, LocalDate today) {
        Gym gym = gymRepository.findById(due.gymId()).orElse(null);
        if (gym == null) {
            return false;
        }
        long daysLeft = ChronoUnit.DAYS.between(today, due.paidUntil());
        int threshold = threshold(daysLeft, THRESHOLDS);
        String when = daysLeft == 1 ? "tomorrow" : "in " + daysLeft + " days";
        return notificationService.notifyOwner(gym.getId(), NotificationType.GYM_SUBSCRIPTION_EXPIRY, "Subscription ends " + when,
                "The PulsePort subscription of " + gym.getName() + " ends on " + due.paidUntil()
                        + ". Contact PulsePort to renew and avoid interruption.",
                "GYM_SUBSCRIPTION_EXPIRY:" + gym.getId() + ":" + due.paidUntil() + ":" + threshold, true);
    }

    @Override
    protected String describe(Due due) {
        return "gym " + due.gymId();
    }
}
