package com.pulseport.member;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.SortGuard;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymPlanLimits;
import com.pulseport.gym.GymRepository;
import com.pulseport.member.dto.MemberDetailDto;
import com.pulseport.member.dto.MemberListItemDto;
import com.pulseport.member.dto.MemberStatusRequest;
import com.pulseport.member.dto.UpdateMemberRequest;
import com.pulseport.membership.FreezeService;
import com.pulseport.membership.MemberCoverage;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MembershipService;
import com.pulseport.membership.MembershipState;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.security.AccountStateCache;
import com.pulseport.security.RefreshTokenService;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Staff view of members (spec 9.7, D5): the Gym Owner sees every branch (optionally one branchId),
 * a Branch Admin only their own branch, whatever is passed. Lists use the Hibernate filters; single
 * members go through {@link ScopedMembers}.
 */
@Service
@RequiredArgsConstructor
public class MemberManagementService {

    static final Set<String> SORTABLE = Set.of("id", "fullName", "userCode", "createdAt", "approvedAt");

    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final BranchRepository branchRepository;
    private final GymRepository gymRepository;
    private final MembershipService membershipService;
    private final GymPlanLimits gymPlanLimits;
    private final ScopedMembers scopedMembers;
    private final RefreshTokenService refreshTokenService;
    private final AccountStateCache accountStateCache;
    private final FreezeService freezeService;
    private final PhoneMatches phoneMatches;
    private final Clock clock;

    /**
     * @param status           ACTIVE or INACTIVE; by default both (pending and rejected registrations
     *                         are listed under approvals, not here)
     * @param membershipState  coverage today: ACTIVE, EXPIRING or EXPIRED
     * @param search           part of the name, member code, email or phone (case-insensitive)
     */
    @Transactional(readOnly = true)
    public PageResponse<MemberListItemDto> list(MemberStatusRequest.Status status, Long branchId, MembershipState membershipState,
                                                String search, Pageable pageable) {
        LocalDate today = membershipService.today();
        Specification<User> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("role"), Role.MEMBER),
                cb.isNull(root.get("anonymizedAt")),
                status != null ? cb.equal(root.get("status"), status.name()) : root.get("status").in("ACTIVE", "INACTIVE"));
        if (branchId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("branchId"), branchId));
        }
        if (search != null && !search.isBlank()) {
            String like = "%" + search.trim().toLowerCase().replace("%", "\\%").replace("_", "\\_") + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("fullName")), like, '\\'),
                    cb.like(cb.lower(root.get("email")), like, '\\'),
                    cb.like(cb.lower(root.get("userCode")), like, '\\'),
                    cb.like(root.get("phone"), like, '\\')));
        }
        if (membershipState != null) {
            spec = spec.and((root, query, cb) -> coverage(membershipState, root, query, cb, today));
        }
        Page<User> page = userRepository.findAll(spec, SortGuard.allow(pageable, SORTABLE));
        List<User> members = page.getContent();
        Map<Long, List<MemberMembership>> memberships = membershipService.activeMemberships(members.stream().map(User::getId).toList());
        Map<Long, String> planNames = membershipService.planNames(memberships.values().stream().flatMap(List::stream)
                .map(MemberMembership::getPlanId).toList());
        Map<Long, String> branchNames = branchNames(members);
        return PageResponse.from(page, members.stream().map(u -> {
            MemberCoverage coverage = MemberCoverage.of(memberships.getOrDefault(u.getId(), List.of()), today);
            MemberMembership current = coverage.current();
            return new MemberListItemDto(u.getId(), u.getUserCode(), u.getFullName(), u.getEmail(), u.getPhone(), u.getBranchId(),
                    branchNames.get(u.getBranchId()), u.getStatus(), coverage.state(),
                    current != null ? planNames.get(current.getPlanId()) : null, coverage.paidUntil(),
                    current != null ? ChronoUnit.DAYS.between(today, coverage.paidUntil()) : null, u.getApprovedAt(), u.getCreatedAt());
        }).toList());
    }

    @Transactional(readOnly = true)
    public MemberDetailDto get(Long memberId) {
        return detail(scopedMembers.require(memberId));
    }

    @Transactional
    @Audited(action = "MEMBER_UPDATED", targetType = "USER", targetId = "#memberId", gymId = "#result.gymId()",
            details = "{fullName: #request.fullName(), phone: #request.phone()}")
    public MemberDetailDto update(Long memberId, UpdateMemberRequest request) {
        User member = scopedMembers.require(memberId);
        if (!request.phone().equals(member.getPhone())) {
            phoneMatches.requireConfirmed(member.getGymId(), request.phone(), memberId, request.confirmDuplicatePhone());
        }
        member.setFullName(request.fullName().trim());
        member.setPhone(request.phone());
        userRepository.save(member);
        MemberProfile profile = memberProfileRepository.findById(memberId).orElseGet(() -> MemberProfile.builder()
                .userId(memberId).gymId(member.getGymId()).branchId(member.getBranchId()).build());
        profile.setGender(request.gender());
        profile.setDateOfBirth(request.dateOfBirth());
        profile.setEmergencyContact(request.emergencyContact() == null || request.emergencyContact().isBlank()
                ? null : request.emergencyContact().trim());
        profile.setUpdatedAt(Instant.now(clock));
        memberProfileRepository.save(profile);
        return detail(member);
    }

    /**
     * Activates or deactivates an approved member. Deactivating signs the member out everywhere at
     * once; reactivating needs room under the gym's max_members (checked with the gym row locked).
     */
    @Transactional
    @Audited(action = "MEMBER_STATUS_CHANGED", targetType = "USER", targetId = "#memberId", gymId = "#result.gymId()",
            details = "{status: #status.name()}")
    public MemberDetailDto changeStatus(Long memberId, MemberStatusRequest.Status status) {
        Gym gym = lockOwnGym();
        User member = scopedMembers.require(memberId);
        String current = member.getStatus() == null ? "" : member.getStatus().toUpperCase();
        if (!current.equals("ACTIVE") && !current.equals("INACTIVE")) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "A " + current + " registration is handled under approvals");
        }
        if (current.equals(status.name())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Member is already " + status);
        }
        if (status == MemberStatusRequest.Status.ACTIVE) {
            gymPlanLimits.requireRoomForActiveMember(gym);
        }
        member.setStatus(status.name());
        userRepository.save(member);
        if (status == MemberStatusRequest.Status.INACTIVE) {
            refreshTokenService.revokeAllForUser(member.getId());
        }
        accountStateCache.evictUser(member.getId());
        return detail(member);
    }

    private MemberDetailDto detail(User member) {
        LocalDate today = membershipService.today();
        MemberCoverage coverage = MemberCoverage.of(
                membershipService.activeMemberships(List.of(member.getId())).getOrDefault(member.getId(), List.of()), today);
        MemberMembership current = coverage.current();
        String planName = current == null ? null : membershipService.planNames(List.of(current.getPlanId())).get(current.getPlanId());
        MemberDetailDto.Profile profile = memberProfileRepository.findById(member.getId()).map(p -> new MemberDetailDto.Profile(
                p.getGender(), p.getDateOfBirth(), p.getHeightCm(), p.getFitnessGoal(), p.getEmergencyContact(), p.getStepGoal(),
                p.getSleepGoalMinutes(), p.getWaterGoal(), p.getCurrentStreak(), p.getLongestStreak(),
                Boolean.TRUE.equals(p.getHealthDataConsent()), p.getConsentAt(), Boolean.TRUE.equals(p.getAiBuddyEnabled()),
                p.getBuddyLanguage())).orElse(null);
        String branchName = member.getBranchId() == null ? null
                : branchRepository.findById(member.getBranchId()).map(Branch::getName).orElse(null);
        return new MemberDetailDto(member.getId(), member.getUserCode(), member.getFullName(), member.getEmail(), member.getPhone(),
                member.getGymId(), member.getBranchId(), branchName, member.getStatus(), member.getApprovedAt(), member.getCreatedAt(),
                member.getLastLoginAt(), profile, coverage.state(), coverage.paidUntil(),
                current == null ? null : membershipService.toDto(current, planName, today),
                freezeService.currentOrNextDto(member.getId(), today).orElse(null));
    }

    /** Coverage today as a predicate (matches {@link MemberCoverage}). */
    private static Predicate coverage(MembershipState state, Root<User> member, CriteriaQuery<?> query, CriteriaBuilder cb,
                                      LocalDate today) {
        Subquery<Long> covering = query.subquery(Long.class);
        Root<MemberMembership> c = covering.from(MemberMembership.class);
        covering.select(c.get("id")).where(cb.equal(c.get("memberId"), member.get("id")),
                cb.equal(c.get("status"), MembershipStatus.ACTIVE),
                cb.lessThanOrEqualTo(c.get("startDate"), today), cb.greaterThanOrEqualTo(c.get("endDate"), today));
        Subquery<Long> lasting = query.subquery(Long.class);
        Root<MemberMembership> l = lasting.from(MemberMembership.class);
        lasting.select(l.get("id")).where(cb.equal(l.get("memberId"), member.get("id")),
                cb.equal(l.get("status"), MembershipStatus.ACTIVE),
                cb.greaterThan(l.get("endDate"), today.plusDays(MembershipState.EXPIRING_WITHIN_DAYS - 1L)));
        return switch (state) {
            case ACTIVE -> cb.and(cb.exists(covering), cb.exists(lasting));
            case EXPIRING -> cb.and(cb.exists(covering), cb.not(cb.exists(lasting)));
            case EXPIRED -> cb.not(cb.exists(covering));
        };
    }

    private Map<Long, String> branchNames(List<User> members) {
        return branchRepository.findAllById(members.stream().map(User::getBranchId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Branch::getId, Branch::getName));
    }

    private Gym lockOwnGym() {
        Long gymId = TenantContext.getGymId();
        return (gymId == null ? Optional.<Gym>empty() : gymRepository.findByIdForUpdate(gymId))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
    }
}
