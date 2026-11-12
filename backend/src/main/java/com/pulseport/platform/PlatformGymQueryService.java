package com.pulseport.platform;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.PublicUrls;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionCoverage;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.platform.dto.GymDetailDto;
import com.pulseport.platform.dto.GymListItemDto;
import com.pulseport.platform.dto.GymSubscriptionDto;
import com.pulseport.security.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Read side of gym management for the Platform Admin: gym list and gym detail (spec 9.5; counts, admins and join links D96). */
@Service
@RequiredArgsConstructor
public class PlatformGymQueryService {

    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final GymSubscriptionRepository gymSubscriptionRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final Clock clock;
    private final GymDeletionService gymDeletionService;
    private final PublicUrls publicUrls;

    /** The branch of the gym (404 when it is not one of the gym's branches), for its join QR (D96). */
    @Transactional(readOnly = true)
    public Branch branchOf(Long gymId, Long branchId) {
        return branchRepository.findById(branchId).filter(b -> Objects.equals(b.getGymId(), gymId))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Branch not found"));
    }

    @Transactional(readOnly = true)
    public PageResponse<GymListItemDto> list(GymStatus status, String city, String search, Pageable pageable) {
        Page<Gym> page = gymRepository.findAll(GymRepository.filter(status, city, search), pageable);
        List<Long> gymIds = page.getContent().stream().map(Gym::getId).toList();

        Map<Long, List<GymSubscription>> subscriptionsByGym = gymIds.isEmpty() ? Map.of()
                : gymSubscriptionRepository.findByGymIdInAndStatus(gymIds, SubscriptionStatus.ACTIVE).stream()
                        .collect(Collectors.groupingBy(GymSubscription::getGymId));
        Map<Long, SubscriptionPlan> plans = plansById(subscriptionsByGym.values().stream()
                .flatMap(List::stream).map(GymSubscription::getPlanId).distinct().toList());

        Map<Long, Long> branchCounts = new HashMap<>();
        Map<Long, long[]> memberCounts = new HashMap<>();
        if (!gymIds.isEmpty()) {
            branchRepository.countByGymIds(gymIds).forEach(r -> branchCounts.put((Long) r[0], ((Number) r[1]).longValue()));
            userRepository.countMembersByGym(gymIds).forEach(r -> memberCounts.put((Long) r[0],
                    new long[] {((Number) r[1]).longValue(), ((Number) r[2]).longValue()}));
        }

        List<GymListItemDto> items = page.getContent().stream().map(gym -> {
            SubscriptionCoverage coverage = SubscriptionCoverage.of(
                    subscriptionsByGym.getOrDefault(gym.getId(), List.of()), today(gym));
            SubscriptionPlan plan = coverage.current() != null ? plans.get(coverage.current().getPlanId()) : null;
            long[] members = memberCounts.getOrDefault(gym.getId(), new long[2]);
            return new GymListItemDto(gym.getId(), gym.getGymCode(), gym.getName(), gym.getOwnerName(),
                    gym.getEmail(), gym.getPhone(), gym.getCity(), gym.getState(), gym.getStatus(),
                    plan != null ? plan.getName() : null, coverage.paidUntil(), gym.getCreatedAt(), gym.getApprovedAt(),
                    branchCounts.getOrDefault(gym.getId(), 0L), members[0], members[1],
                    coverage.current() != null ? "ACTIVE" : coverage.upcoming() != null ? "UPCOMING" : "NONE");
        }).toList();
        return PageResponse.from(page, items);
    }

    @Transactional(readOnly = true)
    public GymDetailDto detail(Long gymId) {
        Gym gym = gymRepository.findById(gymId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));

        List<GymSubscription> active = gymSubscriptionRepository.findByGymIdAndStatus(gymId, SubscriptionStatus.ACTIVE);
        SubscriptionCoverage coverage = SubscriptionCoverage.of(active, today(gym));
        Map<Long, SubscriptionPlan> plans = plansById(active.stream().map(GymSubscription::getPlanId).distinct().toList());
        SubscriptionPlan currentPlan = coverage.current() != null ? plans.get(coverage.current().getPlanId()) : null;

        GymDetailDto.Owner owner = userRepository.findByGymIdAndRole(gymId, Role.GYM_OWNER)
                .map(PlatformGymQueryService::owner).orElse(null);
        Map<Long, long[]> memberCounts = new HashMap<>();
        userRepository.countMembersByBranch(gymId).forEach(r -> memberCounts.put((Long) r[0], new long[] {
                ((Number) r[1]).longValue(), ((Number) r[2]).longValue(), ((Number) r[3]).longValue()}));
        Map<Long, List<GymDetailDto.BranchAdmin>> admins = userRepository.findByGymIdAndRoleOrderByIdAsc(gymId, Role.BRANCH_ADMIN)
                .stream().filter(u -> u.getBranchId() != null)
                .collect(Collectors.groupingBy(User::getBranchId, Collectors.mapping(u -> new GymDetailDto.BranchAdmin(u.getId(),
                        u.getFullName(), u.getStaffCode(), u.getEmail(), u.getPhone(), u.getStatus()), Collectors.toList())));
        List<GymDetailDto.BranchSummary> branches = branchRepository.findByGymId(gymId).stream()
                .sorted(Comparator.comparing(Branch::getId))
                .map(b -> {
                    long[] m = memberCounts.getOrDefault(b.getId(), new long[3]);
                    return new GymDetailDto.BranchSummary(b.getId(), b.getBranchCode(), b.getName(), b.getCity(),
                            b.getPhone(), b.getStatus(), Boolean.TRUE.equals(b.getAttendanceEnabled()), b.getCreatedAt(),
                            b.getAddress(), Boolean.TRUE.equals(b.getGeofenceEnabled()), m[0], m[1], m[2],
                            publicUrls.branchJoin(b.getMemberQrToken()), admins.getOrDefault(b.getId(), List.of()));
                })
                .toList();
        GymDetailDto.Usage usage = new GymDetailDto.Usage(
                branchRepository.countByGymIdAndStatus(gymId, BranchStatus.ACTIVE),
                currentPlan != null ? currentPlan.getMaxBranches() : null,
                userRepository.countByGymIdAndRoleAndStatus(gymId, Role.MEMBER, "ACTIVE"),
                currentPlan != null ? currentPlan.getMaxMembers() : null);

        return new GymDetailDto(gym.getId(), gym.getGymCode(), gym.getName(), gym.getOwnerName(), gym.getEmail(),
                gym.getPhone(), gym.getAddress(), gym.getCity(), gym.getState(), gym.getTimezone(), gym.getStatus(),
                gym.getRejectionReason(), gym.getCreatedAt(), gym.getApprovedAt(), gym.getBlockedAt(),
                gym.getDeletionScheduledAt(), gymDeletionService.dueAt(gym), gym.getDeletedAt(), gym.getLogoUrl(),
                referral(gym.getReferredByGymId()), gymRepository.countByReferredByGymId(gym.getId()), owner, branches, usage,
                dto(coverage.current(), plans), dto(coverage.upcoming(), plans), coverage.paidUntil());
    }

    private GymDetailDto.Referral referral(Long referrerId) {
        return referrerId == null ? null : gymRepository.findById(referrerId)
                .map(r -> new GymDetailDto.Referral(r.getId(), r.getGymCode(), r.getName()))
                .orElse(null);
    }

    private Map<Long, SubscriptionPlan> plansById(List<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return subscriptionPlanRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(SubscriptionPlan::getId, Function.identity()));
    }

    private LocalDate today(Gym gym) {
        return LocalDate.now(clock.withZone(ZoneId.of(Objects.requireNonNullElse(gym.getTimezone(), "Asia/Kolkata"))));
    }

    private static GymSubscriptionDto dto(GymSubscription subscription, Map<Long, SubscriptionPlan> plans) {
        return subscription == null ? null : GymSubscriptionDto.of(subscription, plans.get(subscription.getPlanId()));
    }

    private static GymDetailDto.Owner owner(User user) {
        return new GymDetailDto.Owner(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(),
                user.getStatus(), user.getLastLoginAt());
    }
}
