package com.pulseport.jobs;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.util.List;

/**
 * Marks memberships whose last day has passed as EXPIRED and tells the member in-app, unless they
 * are still covered by another membership (renewed). Running it again finds nothing new.
 */
@Component
class ExpireMembershipsStep extends PerItemStep<Long> {

    private final MemberMembershipRepository memberMembershipRepository;
    private final UserRepository userRepository;
    private final GymRepository gymRepository;
    private final NotificationService notificationService;

    ExpireMembershipsStep(PlatformTransactionManager transactionManager, MemberMembershipRepository memberMembershipRepository,
                          UserRepository userRepository, GymRepository gymRepository, NotificationService notificationService) {
        super(transactionManager);
        this.memberMembershipRepository = memberMembershipRepository;
        this.userRepository = userRepository;
        this.gymRepository = gymRepository;
        this.notificationService = notificationService;
    }

    @Override
    public String name() {
        return "MEMBERSHIPS_EXPIRED";
    }

    @Override
    public int order() {
        return 500;
    }

    @Override
    protected List<Long> candidates(LocalDate today) {
        return memberMembershipRepository.findActiveEndedBefore(today).stream().map(MemberMembership::getId).toList();
    }

    @Override
    protected boolean process(Long membershipId, LocalDate today) {
        MemberMembership membership = memberMembershipRepository.findById(membershipId).orElse(null);
        if (membership == null || membership.getStatus() != MembershipStatus.ACTIVE || !membership.getEndDate().isBefore(today)) {
            return false;
        }
        membership.setStatus(MembershipStatus.EXPIRED);
        memberMembershipRepository.save(membership);

        boolean stillCovered = memberMembershipRepository.findLastEndDate(membership.getMemberId(), MembershipStatus.ACTIVE)
                .filter(end -> !end.isBefore(today)).isPresent();
        User member = userRepository.findById(membership.getMemberId()).orElse(null);
        if (!stillCovered && member != null && "ACTIVE".equalsIgnoreCase(member.getStatus())) {
            String gymName = gymRepository.findById(membership.getGymId()).map(Gym::getName).orElse("your gym");
            notificationService.notify(member, NotificationType.MEMBERSHIP_EXPIRED, "Membership expired",
                    "Your membership at " + gymName + " ended on " + membership.getEndDate()
                            + ". Renew at the reception to keep training.",
                    "MEMBERSHIP_EXPIRED:" + membership.getId(), false);
        }
        return true;
    }

    @Override
    protected String describe(Long membershipId) {
        return "membership " + membershipId;
    }
}
