package com.pulseport.membership;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.member.ScopedMembers;
import com.pulseport.membership.dto.FreezeDtos.FreezeDto;
import com.pulseport.membership.dto.FreezeDtos.FreezeRequest;
import com.pulseport.platform.PlanFeature;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Membership freeze (M7.4, feature FREEZE). A freeze pauses the membership covering its start date:
 * that membership's end date and every later ACTIVE membership of the member move by the frozen days.
 * At most {@link #MAX_FREEZES} freezes and {@link #MAX_TOTAL_DAYS} frozen days per membership; a
 * freeze starts within the next 30 days. Ending early gives the unused days back.
 */
@Service
@RequiredArgsConstructor
public class FreezeService {

    public static final int MAX_FREEZES = 2;
    public static final int MAX_TOTAL_DAYS = 90;
    public static final int MAX_START_AHEAD_DAYS = 30;

    private final MembershipFreezeRepository freezeRepository;
    private final MemberMembershipRepository membershipRepository;
    private final MembershipService membershipService;
    private final ScopedMembers scopedMembers;
    private final UserRepository userRepository;
    private final PlanFeatureGuard planFeatureGuard;
    private final Clock clock;

    @Transactional
    @Audited(action = "MEMBERSHIP_FROZEN", targetType = "MEMBER", targetId = "#memberId", gymId = "#result.gymId()",
            details = "{membershipId: #result.membershipId(), startDate: #result.startDate().toString(), days: #result.days()}")
    public FreezeDto freeze(Long memberId, FreezeRequest request) {
        User member = scopedMembers.require(memberId);
        planFeatureGuard.require(member.getGymId(), PlanFeature.FREEZE);
        LocalDate today = membershipService.today();
        LocalDate start = request.startDate() == null ? today : request.startDate();
        if (start.isBefore(today) || start.isAfter(today.plusDays(MAX_START_AHEAD_DAYS))) {
            throw invalid("startDate", "A freeze starts today or within the next 30 days");
        }
        int days = request.days();
        List<MemberMembership> active = membershipRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId).stream()
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE).toList();
        MemberMembership target = active.stream()
                .filter(m -> !start.isBefore(m.getStartDate()) && !start.isAfter(m.getEndDate()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                        "The member has no active membership on the freeze start date"));
        List<MembershipFreeze> earlier = freezeRepository.findByMembershipId(target.getId());
        if (earlier.size() >= MAX_FREEZES) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "This membership has already been frozen %d times".formatted(MAX_FREEZES));
        }
        int used = earlier.stream().mapToInt(f -> f.getDays() - f.getDaysReturned()).sum();
        if (used + days > MAX_TOTAL_DAYS) {
            throw invalid("days", "Only %d more frozen days are left on this membership".formatted(MAX_TOTAL_DAYS - used));
        }
        LocalDate end = start.plusDays(days - 1L);
        boolean overlaps = freezeRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId).stream()
                .anyMatch(f -> lastFrozenDay(f) != null && !start.isAfter(lastFrozenDay(f)) && !end.isBefore(f.getStartDate()));
        if (overlaps) {
            throw new BusinessException(ErrorCode.DUPLICATE, "The member already has a freeze in these dates");
        }

        shift(active, target, days);
        MembershipFreeze saved = freezeRepository.save(MembershipFreeze.builder().gymId(member.getGymId())
                .branchId(target.getBranchId()).memberId(memberId).membershipId(target.getId()).startDate(start).endDate(end)
                .days(days).reason(request.reason().trim()).createdBy(TenantContext.getUserId()).createdAt(Instant.now(clock)).build());
        return toDto(saved, today, target.getEndDate());
    }

    /**
     * Ends the member's running freeze today (today counts as unfrozen), or cancels one that has not
     * started; the unused days come off the membership again.
     */
    @Transactional
    @Audited(action = "MEMBERSHIP_UNFROZEN", targetType = "MEMBER", targetId = "#memberId", gymId = "#result.gymId()",
            details = "{membershipId: #result.membershipId(), daysReturned: #result.daysReturned()}")
    public FreezeDto unfreeze(Long memberId) {
        User member = scopedMembers.require(memberId);
        planFeatureGuard.require(member.getGymId(), PlanFeature.FREEZE);
        LocalDate today = membershipService.today();
        MembershipFreeze freeze = freezeRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId).stream()
                .filter(f -> f.getEndedEarlyOn() == null && !f.getEndDate().isBefore(today))
                .min(Comparator.comparing(MembershipFreeze::getStartDate))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "The member has no running or planned freeze"));
        LocalDate firstFree = freeze.getStartDate().isAfter(today) ? freeze.getStartDate() : today;
        int unused = (int) ChronoUnit.DAYS.between(firstFree, freeze.getEndDate()) + 1;
        List<MemberMembership> active = membershipRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId).stream()
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE).toList();
        MemberMembership target = active.stream().filter(m -> m.getId().equals(freeze.getMembershipId())).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "The frozen membership is no longer active"));
        shift(active, target, -unused);
        freeze.setDaysReturned(unused);
        freeze.setEndedEarlyOn(today.isAfter(freeze.getStartDate()) ? today : freeze.getStartDate());
        return toDto(freeze, today, target.getEndDate());
    }

    @Transactional(readOnly = true)
    public List<FreezeDto> history(Long memberId) {
        User member = scopedMembers.require(memberId);
        planFeatureGuard.require(member.getGymId(), PlanFeature.FREEZE);
        LocalDate today = membershipService.today();
        List<MembershipFreeze> rows = freezeRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId);
        Map<Long, LocalDate> ends = membershipRepository.findAllById(rows.stream().map(MembershipFreeze::getMembershipId).distinct().toList())
                .stream().collect(Collectors.toMap(MemberMembership::getId, MemberMembership::getEndDate));
        Map<Long, String> names = userRepository.findAllById(rows.stream().map(MembershipFreeze::getCreatedBy).filter(Objects::nonNull)
                .distinct().toList()).stream().collect(Collectors.toMap(User::getId, User::getFullName));
        return rows.stream().map(f -> toDto(f, today, ends.get(f.getMembershipId()), names.get(f.getCreatedBy()))).toList();
    }

    /** The freeze covering the date, if any (check-in and the member views). */
    @Transactional(readOnly = true)
    public Optional<MembershipFreeze> frozenOn(Long memberId, LocalDate date) {
        return freezeRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId).stream().filter(f -> f.covers(date)).findFirst();
    }

    /** The running freeze or, if none, the next planned one. */
    @Transactional(readOnly = true)
    public Optional<MembershipFreeze> currentOrNext(Long memberId, LocalDate today) {
        return freezeRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId).stream()
                .filter(f -> lastFrozenDay(f) != null && !lastFrozenDay(f).isBefore(today))
                .min(Comparator.comparing(MembershipFreeze::getStartDate));
    }

    /** The running or next planned freeze as shown to staff and the member. */
    @Transactional(readOnly = true)
    public Optional<FreezeDto> currentOrNextDto(Long memberId, LocalDate today) {
        return currentOrNext(memberId, today).map(f -> toDto(f, today,
                membershipRepository.findById(f.getMembershipId()).map(MemberMembership::getEndDate).orElse(null), null));
    }

    /** Moves the target's end date and every later active membership by {@code days} (negative to move back). */
    private void shift(List<MemberMembership> active, MemberMembership target, int days) {
        LocalDate targetEnd = target.getEndDate();
        for (MemberMembership m : active) {
            if (m.getId().equals(target.getId())) {
                m.setEndDate(m.getEndDate().plusDays(days));
            } else if (m.getStartDate().isAfter(targetEnd)) {
                m.setStartDate(m.getStartDate().plusDays(days));
                m.setEndDate(m.getEndDate().plusDays(days));
            }
        }
        membershipRepository.saveAll(active);
    }

    /** Last frozen day, or null when the freeze was cancelled before it started. */
    private static LocalDate lastFrozenDay(MembershipFreeze f) {
        if (f.getEndedEarlyOn() == null) return f.getEndDate();
        LocalDate last = f.getEndedEarlyOn().minusDays(1);
        return last.isBefore(f.getStartDate()) ? null : last;
    }

    private FreezeDto toDto(MembershipFreeze f, LocalDate today, LocalDate membershipEnd) {
        String name = f.getCreatedBy() == null ? null : userRepository.findById(f.getCreatedBy()).map(User::getFullName).orElse(null);
        return toDto(f, today, membershipEnd, name);
    }

    private static FreezeDto toDto(MembershipFreeze f, LocalDate today, LocalDate membershipEnd, String createdByName) {
        LocalDate last = lastFrozenDay(f);
        String state = last == null || last.isBefore(today) ? "ENDED" : f.getStartDate().isAfter(today) ? "PLANNED" : "RUNNING";
        return new FreezeDto(f.getId(), f.getGymId(), f.getMemberId(), f.getMembershipId(), f.getStartDate(), f.getEndDate(), f.getDays(),
                f.getDaysReturned(), f.getReason(), f.getEndedEarlyOn(), state, membershipEnd, createdByName, f.getCreatedAt());
    }

    private static BusinessException invalid(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }
}
