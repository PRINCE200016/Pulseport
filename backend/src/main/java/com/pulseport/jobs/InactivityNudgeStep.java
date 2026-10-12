package com.pulseport.jobs;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.buddy.BuddyCategory;
import com.pulseport.buddy.BuddyCondition;
import com.pulseport.buddy.BuddyTemplateEngine;
import com.pulseport.member.InactiveMemberService;
import com.pulseport.member.InactiveMemberService.NudgeCandidate;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.MemberProfileRepository;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Spec 4.10 step 4: finds members with no log or attendance for {@link InactiveMemberService#DEFAULT_DAYS}
 * days and sends a comeback nudge, in-app only (Appendix C). The key holds the last active date, so a
 * member is nudged once per inactive stretch, never again on a rerun or on the following days. The text is
 * a COMEBACK Buddy template in the member's Buddy language (spec 10.2).
 */
@Component
class InactivityNudgeStep extends PerItemStep<NudgeCandidate> {

    /** A stretch that crossed the threshold up to this many days ago is still nudged (missed job days). */
    static final int CATCH_UP_DAYS = 30;

    private final InactiveMemberService inactiveMemberService;
    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final BuddyTemplateEngine buddyTemplateEngine;
    private final NotificationService notificationService;

    InactivityNudgeStep(PlatformTransactionManager transactionManager, InactiveMemberService inactiveMemberService,
                        UserRepository userRepository, MemberProfileRepository memberProfileRepository,
                        BuddyTemplateEngine buddyTemplateEngine, NotificationService notificationService) {
        super(transactionManager);
        this.inactiveMemberService = inactiveMemberService;
        this.userRepository = userRepository;
        this.memberProfileRepository = memberProfileRepository;
        this.buddyTemplateEngine = buddyTemplateEngine;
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
        MemberProfile profile = memberProfileRepository.findById(member.getId()).orElse(null);
        Map<String, Object> vars = new HashMap<>();
        vars.put("days", ChronoUnit.DAYS.between(candidate.lastActive(), today));
        vars.put("buddy_name", profile == null ? "Pulsy" : profile.getBuddyName());
        String body = buddyTemplateEngine.pick(BuddyCategory.COMEBACK, profile == null ? null : profile.getBuddyLanguage(),
                Set.of(BuddyCondition.ANY), vars, member.getId() + today.toEpochDay());
        return notificationService.notify(member, NotificationType.INACTIVITY_NUDGE, "We miss you!", body,
                "INACTIVITY_NUDGE:" + member.getId() + ":" + candidate.lastActive(), false);
    }

    @Override
    protected String describe(NudgeCandidate candidate) {
        return "member " + candidate.memberId();
    }
}
