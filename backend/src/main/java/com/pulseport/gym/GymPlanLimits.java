package com.pulseport.gym;

import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.platform.SubscriptionPlanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/**
 * Limits of the plan a gym is on today (BR-09). The plan is the one of the period that covers today,
 * or during grace the period that just ended ({@link SubscriptionCoverage#current()}).
 */
@Component
@RequiredArgsConstructor
public class GymPlanLimits {

    private final GymSubscriptionRepository gymSubscriptionRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public Optional<SubscriptionPlan> currentPlan(Gym gym) {
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(gym.getTimezone())));
        List<GymSubscription> active = gymSubscriptionRepository.findByGymIdOrderByStartDateDescIdDesc(gym.getId())
                .stream().filter(s -> s.getStatus() == SubscriptionStatus.ACTIVE).toList();
        GymSubscription current = SubscriptionCoverage.of(active, today).current();
        return current == null ? Optional.empty() : subscriptionPlanRepository.findById(current.getPlanId());
    }

    /**
     * Throws PLAN_LIMIT_REACHED (422) unless the gym can have one more active member (max_members;
     * null means unlimited). Call it with the gym row locked, like {@link #requireRoomForActiveBranch}.
     */
    public void requireRoomForActiveMember(Gym gym) {
        SubscriptionPlan plan = currentPlan(gym).orElseThrow(() -> new BusinessException(ErrorCode.PLAN_LIMIT_REACHED,
                "Your gym has no active subscription. Contact PulsePort to renew."));
        if (plan.getMaxMembers() == null) {
            return;
        }
        long active = userRepository.countActiveMembersOfGym(gym.getId());
        if (active >= plan.getMaxMembers()) {
            throw new BusinessException(ErrorCode.PLAN_LIMIT_REACHED,
                    "Your plan allows %d active members. Upgrade your plan to approve more.".formatted(plan.getMaxMembers()),
                    List.of(new ApiResponse.FieldErrorItem("members", "Plan limit of %d active members reached"
                            .formatted(plan.getMaxMembers()))));
        }
    }

    /**
     * How many more active members the gym may have: empty when unlimited; PLAN_LIMIT_REACHED when the
     * gym has no current subscription. Call it with the gym row locked.
     */
    public java.util.OptionalLong remainingMemberSlots(Gym gym) {
        SubscriptionPlan plan = currentPlan(gym).orElseThrow(() -> new BusinessException(ErrorCode.PLAN_LIMIT_REACHED,
                "Your gym has no active subscription. Contact PulsePort to renew."));
        if (plan.getMaxMembers() == null) {
            return java.util.OptionalLong.empty();
        }
        return java.util.OptionalLong.of(Math.max(0, plan.getMaxMembers() - userRepository.countActiveMembersOfGym(gym.getId())));
    }

    /**
     * Throws PLAN_LIMIT_REACHED (422) unless the gym can have one more active branch. Call it with the
     * gym row locked ({@link GymRepository#findByIdForUpdate}) so concurrent requests cannot both
     * take the last slot.
     */
    public void requireRoomForActiveBranch(Gym gym) {
        SubscriptionPlan plan = currentPlan(gym).orElseThrow(() -> new BusinessException(ErrorCode.PLAN_LIMIT_REACHED,
                "Your gym has no active subscription. Contact PulsePort to renew."));
        long active = branchRepository.countByGymIdAndStatus(gym.getId(), BranchStatus.ACTIVE);
        if (active >= plan.getMaxBranches()) {
            throw new BusinessException(ErrorCode.PLAN_LIMIT_REACHED,
                    "Your plan allows %d active branch%s. Upgrade your plan to add more."
                            .formatted(plan.getMaxBranches(), plan.getMaxBranches() == 1 ? "" : "es"),
                    List.of(new ApiResponse.FieldErrorItem("branches", "Plan limit of %d active branches reached"
                            .formatted(plan.getMaxBranches()))));
        }
    }
}
