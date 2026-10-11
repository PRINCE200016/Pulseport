package com.pulseport.jobs;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import com.pulseport.security.Role;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Reminds members 7, 3 and 1 day(s) before their membership ends (email and in-app) and tells the
 * Branch Admins of the member's current branch in-app (spec Appendix C). Renewed memberships are
 * skipped; a missed day is caught up by the next threshold, still only once.
 */
@Component
class MembershipReminderStep extends PerItemStep<MemberMembership> {

    static final int[] THRESHOLDS = {1, 3, 7};

    private final MemberMembershipRepository memberMembershipRepository;
    private final UserRepository userRepository;
    private final GymRepository gymRepository;
    private final NotificationService notificationService;

    MembershipReminderStep(PlatformTransactionManager transactionManager, MemberMembershipRepository memberMembershipRepository,
                           UserRepository userRepository, GymRepository gymRepository, NotificationService notificationService) {
        super(transactionManager);
        this.memberMembershipRepository = memberMembershipRepository;
        this.userRepository = userRepository;
        this.gymRepository = gymRepository;
        this.notificationService = notificationService;
    }

    @Override
    public String name() {
        return "MEMBERSHIP_EXPIRY_REMINDERS";
    }

    @Override
    public int order() {
        return 600;
    }

    @Override
    protected List<MemberMembership> candidates(LocalDate today) {
        return memberMembershipRepository.findDueForReminder(today, today.plusDays(THRESHOLDS[THRESHOLDS.length - 1]));
    }

    @Override
    protected boolean process(MemberMembership membership, LocalDate today) {
        User member = userRepository.findById(membership.getMemberId()).orElse(null);
        if (member == null) {
            return false;
        }
        long daysLeft = ChronoUnit.DAYS.between(today, membership.getEndDate());
        int threshold = threshold(daysLeft, THRESHOLDS);
        String key = "MEMBERSHIP_EXPIRY:" + membership.getId() + ":" + threshold;
        String when = daysLeft == 0 ? "today" : daysLeft == 1 ? "tomorrow" : "in " + daysLeft + " days";
        String gymName = gymRepository.findById(membership.getGymId()).map(Gym::getName).orElse("your gym");

        boolean created = notificationService.notify(member, NotificationType.MEMBERSHIP_EXPIRY, "Membership ends " + when,
                "Your membership at " + gymName + " ends on " + membership.getEndDate() + ". Renew at the reception to keep going.",
                key, true);
        for (User admin : userRepository.findByGymIdAndBranchIdAndRoleAndStatus(member.getGymId(), member.getBranchId(),
                Role.BRANCH_ADMIN, "ACTIVE")) {
            notificationService.notify(admin, NotificationType.MEMBERSHIP_EXPIRY, "Membership ends " + when,
                    member.getFullName() + " (" + member.getUserCode() + ") ends on " + membership.getEndDate() + ".", key, false);
        }
        return created;
    }

    @Override
    protected String describe(MemberMembership membership) {
        return "membership " + membership.getId();
    }
}
