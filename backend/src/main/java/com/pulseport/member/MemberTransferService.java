package com.pulseport.member;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.SortGuard;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.BranchStatus;
import com.pulseport.member.dto.MemberTransferDto;
import com.pulseport.member.dto.MemberTransferResultDto;
import com.pulseport.member.dto.TransferMemberRequest;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberCoverage;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipService;
import com.pulseport.security.AccountStateCache;
import com.pulseport.security.RefreshTokenService;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Branch transfers by the Gym Owner (spec 4.7, BR-08, M5.5).
 * <ul>
 *   <li>The member's branch (users and member_profiles) changes; past records keep their branch and
 *       the member code stays. Branch Admin scope follows the current branch (D5), so the old
 *       branch loses the member (404) and the new one sees the full history.</li>
 *   <li>Tokens carry the branch: all refresh tokens are revoked and the account cache evicted, so
 *       the member's next request gets TOKEN_INVALID "Your branch has changed" (D26).</li>
 *   <li>Memberships are not changed: ALL_BRANCHES keeps covering; a SINGLE_BRANCH plan of another
 *       branch sets newPlanRequired so the UI prompts for a new plan.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class MemberTransferService {

    static final Set<String> SORTABLE = Set.of("id", "transferredAt");

    private final MemberBranchTransferRepository transferRepository;
    private final ScopedMembers scopedMembers;
    private final BranchService branchService;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final MembershipService membershipService;
    private final MembershipPlanRepository membershipPlanRepository;
    private final RefreshTokenService refreshTokenService;
    private final AccountStateCache accountStateCache;
    private final EntityManager entityManager;
    private final Clock clock;

    @Transactional
    @Audited(action = "MEMBER_TRANSFERRED", targetType = "USER", targetId = "#memberId", gymId = "#result.transfer().gymId()",
            details = "{fromBranchId: #result.transfer().fromBranchId(), toBranchId: #result.transfer().toBranchId(), "
                    + "reason: #result.transfer().reason(), newPlanRequired: #result.newPlanRequired()}")
    public MemberTransferResultDto transfer(Long memberId, TransferMemberRequest request) {
        User member = scopedMembers.require(memberId);
        // Two simultaneous transfers of one member serialise here; the second sees the first's branch
        entityManager.refresh(member, LockModeType.PESSIMISTIC_WRITE);
        Branch target = branchService.scopedBranch(request.toBranchId());
        if (Objects.equals(member.getBranchId(), target.getId())) {
            throw toBranchError("The member is already in this branch");
        }
        if (target.getStatus() != BranchStatus.ACTIVE) {
            throw toBranchError("Choose an active branch");
        }
        Long fromBranchId = member.getBranchId();
        member.setBranchId(target.getId());
        userRepository.save(member);
        memberProfileRepository.findById(memberId).ifPresent(profile -> {
            profile.setBranchId(target.getId());
            memberProfileRepository.save(profile);
        });
        MemberBranchTransfer saved = transferRepository.save(MemberBranchTransfer.builder()
                .gymId(member.getGymId()).memberId(memberId).fromBranchId(fromBranchId).toBranchId(target.getId())
                .reason(request.reason().trim()).transferredBy(TenantContext.getUserId()).transferredAt(clock.instant())
                .build());
        refreshTokenService.revokeAllForUser(memberId);
        accountStateCache.evictUser(memberId);

        LocalDate today = membershipService.today();
        List<MemberMembership> memberships = membershipService.activeMemberships(List.of(memberId))
                .getOrDefault(memberId, List.of());
        Map<Long, MembershipPlan> plans = membershipPlanRepository.findAllById(
                        memberships.stream().map(MemberMembership::getPlanId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(MembershipPlan::getId, Function.identity()));
        boolean newPlanRequired = memberships.stream()
                .filter(m -> !m.getEndDate().isBefore(today))
                .map(m -> plans.get(m.getPlanId()))
                .anyMatch(p -> p != null && p.getAccessType() == AccessType.SINGLE_BRANCH
                        && !Objects.equals(p.getBranchId(), target.getId()));
        MemberMembership current = MemberCoverage.of(memberships, today).current();
        MembershipPlan currentPlan = current == null ? null : plans.get(current.getPlanId());
        return new MemberTransferResultDto(toDtos(List.of(saved)).get(0),
                currentPlan == null ? null : currentPlan.getName(),
                currentPlan == null ? null : currentPlan.getAccessType(), newPlanRequired);
    }

    /** Transfer history of the caller's gym (tenant filter); optional member and branch (either side) filters. */
    @Transactional(readOnly = true)
    public PageResponse<MemberTransferDto> list(Long memberId, Long branchId, Pageable pageable) {
        Page<MemberBranchTransfer> page = transferRepository.search(memberId, branchId, SortGuard.allow(pageable, SORTABLE));
        return PageResponse.from(page, toDtos(page.getContent()));
    }

    private List<MemberTransferDto> toDtos(List<MemberBranchTransfer> transfers) {
        Set<Long> userIds = new HashSet<>();
        Set<Long> branchIds = new HashSet<>();
        for (MemberBranchTransfer t : transfers) {
            userIds.add(t.getMemberId());
            if (t.getTransferredBy() != null) {
                userIds.add(t.getTransferredBy());
            }
            branchIds.add(t.getFromBranchId());
            branchIds.add(t.getToBranchId());
        }
        Map<Long, User> users = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, String> branchNames = branchRepository.findAllById(branchIds).stream()
                .collect(Collectors.toMap(Branch::getId, Branch::getName));
        return transfers.stream().map(t -> {
            User member = users.get(t.getMemberId());
            User by = t.getTransferredBy() == null ? null : users.get(t.getTransferredBy());
            return new MemberTransferDto(t.getId(), t.getGymId(), t.getMemberId(),
                    member == null ? null : member.getUserCode(), member == null ? null : member.getFullName(),
                    t.getFromBranchId(), branchNames.get(t.getFromBranchId()), t.getToBranchId(), branchNames.get(t.getToBranchId()),
                    t.getReason(), t.getTransferredBy(), by == null ? null : by.getFullName(), t.getTransferredAt());
        }).toList();
    }

    private static BusinessException toBranchError(String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message,
                List.of(new ApiResponse.FieldErrorItem("toBranchId", message)));
    }
}
