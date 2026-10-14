package com.pulseport.welcome;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.branding.GymPage;
import com.pulseport.branding.GymPageRepository;
import com.pulseport.common.PublicUrls;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.platform.SubscriptionPlanRepository;
import com.pulseport.security.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

/**
 * Collects what a welcome kit shows (W3) inside the approval's own transaction, just before it
 * commits (a before-commit listener), on the same connection: loading it after commit in a new
 * transaction would need a second pooled connection per request and can exhaust the small pool
 * under concurrent approvals. Only finds by id: the ids come from the approval itself.
 */
@Service
@RequiredArgsConstructor
public class WelcomeKitData {

    private final UserRepository userRepository;
    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final GymPageRepository gymPageRepository;
    private final MemberMembershipRepository membershipRepository;
    private final MembershipPlanRepository membershipPlanRepository;
    private final GymSubscriptionRepository subscriptionRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final PublicUrls publicUrls;

    @Transactional(propagation = Propagation.MANDATORY)
    public MemberWelcome member(Long memberId, Long membershipId) {
        User member = userRepository.findById(memberId).orElseThrow();
        Gym gym = gymRepository.findById(member.getGymId()).orElseThrow();
        Branch branch = branchRepository.findById(member.getBranchId()).orElseThrow();
        MemberMembership membership = membershipRepository.findById(membershipId).orElseThrow();
        MembershipPlan plan = membershipPlanRepository.findById(membership.getPlanId()).orElseThrow();
        GymPage page = gymPageRepository.findById(gym.getId()).orElse(null);
        String address = String.join(", ", java.util.stream.Stream.of(branch.getAddress(), branch.getCity())
                .filter(s -> s != null && !s.isBlank()).toList());
        return new MemberWelcome(member.getEmail(), member.getFullName(), member.getUserCode(), gym.getName(), gym.getGymCode(),
                gym.getLogoUrl(), branch.getName(), address.isEmpty() ? null : address, branch.getPhone(),
                page == null ? null : page.getWhatsapp(), page == null ? null : page.getWelcomeMessage(),
                page == null ? List.of() : List.copyOf(page.getFacilities()), page == null ? List.of() : List.copyOf(page.getOpeningHours()),
                plan.getName(), membership.getStartDate(), membership.getEndDate(), publicUrls.login());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public GymWelcome gym(Long gymId, Long subscriptionId) {
        Gym gym = gymRepository.findById(gymId).orElseThrow();
        User owner = userRepository.findByGymIdAndRole(gymId, Role.GYM_OWNER).orElseThrow();
        GymSubscription subscription = subscriptionRepository.findById(subscriptionId).orElseThrow();
        SubscriptionPlan plan = subscriptionPlanRepository.findById(subscription.getPlanId()).orElseThrow();
        Branch first = branchRepository.findByGymId(gymId).stream().min(Comparator.comparing(Branch::getId)).orElse(null);
        return new GymWelcome(owner.getEmail(), owner.getFullName(), gym.getName(), gym.getGymCode(), plan.getName(),
                subscription.getStartDate(), subscription.getEndDate(), plan.getMaxBranches(), plan.getMaxMembers(),
                Boolean.TRUE.equals(plan.getAiBuddyEnabled()), first == null ? null : first.getName(),
                first == null ? null : publicUrls.branchJoin(first.getMemberQrToken()), publicUrls.login());
    }
}
