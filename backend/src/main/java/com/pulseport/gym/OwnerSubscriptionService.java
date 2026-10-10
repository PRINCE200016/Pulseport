package com.pulseport.gym;

import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.dto.OwnerSubscriptionDto;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.platform.SubscriptionPlanRepository;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** "My subscription" for the Gym Owner. The gym always comes from the caller's token. */
@Service
@RequiredArgsConstructor
public class OwnerSubscriptionService {

    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final GymSubscriptionRepository gymSubscriptionRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public OwnerSubscriptionDto mySubscription() {
        Long gymId = TenantContext.getGymId();
        Gym gym = gymId == null ? null : gymRepository.findById(gymId).orElse(null);
        if (gym == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Gym not found");
        }

        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(gym.getTimezone())));
        List<GymSubscription> active = gymSubscriptionRepository.findByGymIdAndStatus(gymId, SubscriptionStatus.ACTIVE);
        SubscriptionCoverage coverage = SubscriptionCoverage.of(active, today);
        Map<Long, SubscriptionPlan> plans = subscriptionPlanRepository
                .findAllById(active.stream().map(GymSubscription::getPlanId).distinct().toList())
                .stream().collect(Collectors.toMap(SubscriptionPlan::getId, Function.identity()));
        SubscriptionPlan plan = coverage.current() != null ? plans.get(coverage.current().getPlanId()) : null;

        OwnerSubscriptionDto.Usage usage = new OwnerSubscriptionDto.Usage(
                branchRepository.countByGymIdAndStatus(gymId, "ACTIVE"),
                plan != null ? plan.getMaxBranches() : null,
                userRepository.countByGymIdAndRoleAndStatus(gymId, Role.MEMBER, "ACTIVE"),
                plan != null ? plan.getMaxMembers() : null);

        return new OwnerSubscriptionDto(gym.getGymCode(), gym.getName(), gym.getStatus(),
                plan == null ? null : new OwnerSubscriptionDto.Plan(plan.getName(), plan.getBillingCycle(),
                        plan.getPrice(), plan.getMaxBranches(), plan.getMaxMembers(),
                        Boolean.TRUE.equals(plan.getAiBuddyEnabled()), plan.getAiDailyLimitPerMember()),
                period(coverage.current(), plans, today), period(coverage.upcoming(), plans, today),
                coverage.paidUntil(), usage);
    }

    private static OwnerSubscriptionDto.Period period(GymSubscription s, Map<Long, SubscriptionPlan> plans, LocalDate today) {
        if (s == null) {
            return null;
        }
        SubscriptionPlan plan = plans.get(s.getPlanId());
        return new OwnerSubscriptionDto.Period(plan != null ? plan.getName() : null, s.getStartDate(), s.getEndDate(),
                s.getGraceEndDate(), ChronoUnit.DAYS.between(today, s.getEndDate()));
    }
}
