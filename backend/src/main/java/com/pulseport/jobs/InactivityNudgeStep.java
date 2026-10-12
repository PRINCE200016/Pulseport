package com.pulseport.jobs;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.member.InactiveMemberService;
import com.pulseport.member.InactiveMemberService.NudgeCandidate;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.util.List;

/**
 * Spec 4.10 step 4: finds members with no log or attendance for {@link InactiveMemberService#DEFAULT_DAYS}
 * days and sends a comeback nudge, in-app only (Appendix C). The key holds the last active date, so a
 * member is nudged once per inactive stretch, never again on a rerun or on the following days.
 */
@Component
class InactivityNudgeStep extends PerItemStep<NudgeCandidate> {

    /** A stretch that crossed the threshold up to this many days ago is still nudged (missed job days). */
    static final int CATCH_UP_DAYS = 30;

    private final InactiveMemberService inactiveMemberService;
    private final UserRepository userRepository;
    private final GymRepository gymRepository;
    private final NotificationService notificationService;

    InactivityNudgeStep(PlatformTransactionManager transactionManager, InactiveMemberService inactiveMemberService,
                        UserRepository userRepository, GymRepository gymRepository, NotificationService notificationService) {
        super(transactionManager);
        this.inactiveMemberService = inactiveMemberService;
        this.userRepository = userRepository;
        this.gymRepository = gymRepository;
        this.notificationService = notificationService;
    }

    @Override
    public String name() {
        return "INACTIVITY_NUDGES";
    }

    @Override
    public int order() {
        return 750;
    }

    @Override
    protected List<NudgeCandidate> candidates(LocalDate today) {
        // shortcut: uses the platform date for every gym (all gyms are Asia/Kolkata today); per-gym dates if other timezones appear.
        LocalDate since = today.minusDays(InactiveMemberService.DEFAULT_DAYS);
        return inactiveMemberService.nudgeCandidates(since, since.minusDays(CATCH_UP_DAYS));
    }

    @Override
    protected boolean process(NudgeCandidate candidate, LocalDate today) {
        User member = userRepository.findById(candidate.memberId()).orElse(null);
        if (member == null) {
            return false;
        }
        String gymName = gymRepository.findById(member.getGymId()).map(Gym::getName).orElse("your gym");
        return notificationService.notify(member, NotificationType.INACTIVITY_NUDGE, "We miss you!",
                "You have not logged any activity since " + candidate.lastActive() + ". Log today's steps or a short workout, "
                        + "or drop in at " + gymName + ", and get your streak going again.",
                "INACTIVITY_NUDGE:" + member.getId() + ":" + candidate.lastActive(), false);
    }

    @Override
    protected String describe(NudgeCandidate candidate) {
        return "member " + candidate.memberId();
    }
}
