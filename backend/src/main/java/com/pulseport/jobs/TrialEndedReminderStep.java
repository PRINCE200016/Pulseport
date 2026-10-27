package com.pulseport.jobs;

import com.pulseport.enquiry.Enquiry;
import com.pulseport.enquiry.EnquiryRepository;
import com.pulseport.enquiry.TrialVisitRepository;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.util.List;

/**
 * Asks the branch staff (and the owner) to convert a guest whose trial pass ended (D76). Trials that
 * ended in the last 7 days and are still in TRIAL; one notification per enquiry (its refKey), so a rerun
 * or a missed day sends nothing twice.
 */
@Component
class TrialEndedReminderStep extends PerItemStep<Enquiry> {

    static final int CATCH_UP_DAYS = 7;

    private final EnquiryRepository enquiryRepository;
    private final TrialVisitRepository visitRepository;
    private final NotificationService notificationService;

    TrialEndedReminderStep(PlatformTransactionManager transactionManager, EnquiryRepository enquiryRepository,
                           TrialVisitRepository visitRepository, NotificationService notificationService) {
        super(transactionManager);
        this.enquiryRepository = enquiryRepository;
        this.visitRepository = visitRepository;
        this.notificationService = notificationService;
    }

    @Override
    public String name() {
        return "TRIAL_ENDED_REMINDERS";
    }

    @Override
    public int order() {
        return 660;
    }

    @Override
    protected List<Enquiry> candidates(LocalDate today) {
        return enquiryRepository.findTrialsEndedBetween(today.minusDays(CATCH_UP_DAYS), today.minusDays(1));
    }

    @Override
    protected boolean process(Enquiry e, LocalDate today) {
        int visits = visitRepository.findOfEnquiry(e.getGymId(), e.getId()).size();
        notificationService.notifyBranchStaff(e.getGymId(), e.getBranchId(), NotificationType.TRIAL_ENDED,
                "Trial ended: " + e.getName(),
                e.getName() + "'s trial pass ended on " + e.getTrialEnd() + " (" + visits + (visits == 1 ? " visit" : " visits")
                        + "). Convert to member or follow up.",
                "TRIAL_ENDED:" + e.getId());
        return true;
    }

    @Override
    protected String describe(Enquiry e) {
        return "enquiry " + e.getId();
    }
}
