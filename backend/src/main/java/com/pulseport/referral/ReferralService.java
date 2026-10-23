package com.pulseport.referral;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.PublicUrls;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.MemberDecisionEvents;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipShift;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import com.pulseport.platform.PlanFeature;
import com.pulseport.referral.ReferralDtos.ManageReferralDto;
import com.pulseport.referral.ReferralDtos.MyReferralDto;
import com.pulseport.referral.ReferralDtos.MyReferralsDto;
import com.pulseport.referral.ReferralDtos.SettingsRequest;
import com.pulseport.referral.ReferralDtos.SummaryDto;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Member referral rewards (M7.8, feature REFERRALS). A member shares a join link carrying their
 * code; the friend's registration records the referral; when the friend is approved the referrer
 * gets the gym's bonus days on their current or next membership, or as soon as they next get one.
 */
@Service
@RequiredArgsConstructor
public class ReferralService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MemberReferralRepository referralRepository;
    private final UserRepository userRepository;
    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final MemberMembershipRepository membershipRepository;
    private final PlanFeatureGuard planFeatureGuard;
    private final NotificationService notificationService;
    private final CurrentMember currentMember;
    private final PublicUrls publicUrls;
    private final Clock clock;

    /**
     * Records that {@code referred} joined with {@code code}. Unknown codes, codes of another gym or
     * of a member who is not active, and gyms without the feature are ignored: the join goes on.
     */
    @Transactional
    public void recordJoin(Gym gym, User referred, String code) {
        if (code == null || code.isBlank() || !planFeatureGuard.has(gym.getId(), PlanFeature.REFERRALS)) return;
        userRepository.findByReferralCode(code.trim().toUpperCase())
                .filter(r -> r.getRole() == Role.MEMBER && "ACTIVE".equals(r.getStatus()) && gym.getId().equals(r.getGymId()))
                .filter(r -> !r.getId().equals(referred.getId()))
                .ifPresent(r -> referralRepository.save(MemberReferral.builder().gymId(gym.getId()).branchId(referred.getBranchId())
                        .referrerId(r.getId()).referredId(referred.getId()).createdAt(Instant.now(clock)).build()));
    }

    /** The friend was approved: reward the referrer, in the approval's transaction. */
    @EventListener
    @Transactional
    public void onApproved(MemberDecisionEvents.MemberApproved event) {
        referralRepository.findByReferredId(event.memberId()).filter(r -> r.getStatus() == MemberReferral.Status.PENDING).ifPresent(r -> {
            Gym gym = gymRepository.findById(r.getGymId()).orElseThrow();
            int days = gym.getReferralRewardDays() == null ? 0 : gym.getReferralRewardDays();
            if (days <= 0 || !planFeatureGuard.has(gym.getId(), PlanFeature.REFERRALS)) {
                r.setStatus(MemberReferral.Status.NO_REWARD);
                return;
            }
            r.setRewardDays(days);
            r.setStatus(MemberReferral.Status.EARNED);
            give(r, gym);
        });
    }

    /** Gives the referrer rewards they earned while they had no membership (call after a new membership). */
    @Transactional
    public void applyEarned(Long memberId) {
        List<MemberReferral> earned = referralRepository.findEarned(memberId);
        if (earned.isEmpty()) return;
        Gym gym = gymRepository.findById(earned.get(0).getGymId()).orElseThrow();
        earned.forEach(r -> give(r, gym));
    }

    /** Adds the days to the referrer's current or next membership; without one the reward stays EARNED. */
    private void give(MemberReferral r, Gym gym) {
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(gym.getTimezone())));
        List<MemberMembership> active = membershipRepository.findByMemberIdOrderByStartDateDescIdDesc(r.getReferrerId()).stream()
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE).toList();
        Optional<MemberMembership> target = active.stream()
                .filter(m -> !m.getEndDate().isBefore(today))
                .min(Comparator.comparing(MemberMembership::getStartDate));
        if (target.isEmpty()) {
            referralRepository.save(r);
            return;
        }
        MembershipShift.shift(active, target.get(), r.getRewardDays());
        membershipRepository.saveAll(active);
        r.setStatus(MemberReferral.Status.REWARDED);
        r.setMembershipId(target.get().getId());
        r.setRewardedAt(Instant.now(clock));
        referralRepository.save(r);
        String friend = userRepository.findById(r.getReferredId()).map(u -> shortName(u.getFullName())).orElse("Your friend");
        userRepository.findById(r.getReferrerId()).ifPresent(referrer -> notificationService.notify(referrer, NotificationType.REFERRAL_REWARD,
                "You earned %d free days".formatted(r.getRewardDays()),
                "%s joined %s. Your membership now ends on %s.".formatted(friend, gym.getName(), target.get().getEndDate()),
                "REFERRAL_REWARD:" + r.getId(), false));
    }

    /** The member's code, share link and the friends they referred. */
    @Transactional
    public MyReferralsDto mine() {
        User member = currentMember.user();
        planFeatureGuard.require(member.getGymId(), PlanFeature.REFERRALS);
        if (member.getReferralCode() == null) {
            member.setReferralCode(newCode());
            userRepository.save(member);
        }
        Gym gym = gymRepository.findById(member.getGymId()).orElseThrow();
        String link = branchRepository.findById(member.getBranchId()).map(Branch::getMemberQrToken)
                .map(token -> publicUrls.branchJoin(token) + "?ref=" + member.getReferralCode()).orElse(null);
        List<MemberReferral> rows = referralRepository.findByReferrerIdOrderByCreatedAtDesc(member.getId());
        Map<Long, String> names = names(rows.stream().map(MemberReferral::getReferredId).toList());
        long earned = rows.stream().filter(r -> r.getStatus() == MemberReferral.Status.REWARDED).mapToLong(MemberReferral::getRewardDays).sum();
        return new MyReferralsDto(member.getReferralCode(), link, rewardDays(gym), earned, rows.stream()
                .map(r -> new MyReferralDto(shortName(names.get(r.getReferredId())), r.getStatus(), r.getRewardDays(), r.getCreatedAt()))
                .toList());
    }

    @Transactional(readOnly = true)
    public PageResponse<ManageReferralDto> list(Pageable pageable) {
        requireFeature();
        Page<MemberReferral> page = referralRepository.findAllByOrderByCreatedAtDescIdDesc(
                PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100)));
        Map<Long, User> users = userRepository.findAllById(page.getContent().stream()
                        .flatMap(r -> Stream.of(r.getReferrerId(), r.getReferredId())).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return PageResponse.from(page, page.getContent().stream().map(r -> {
            User referrer = users.get(r.getReferrerId());
            User referred = users.get(r.getReferredId());
            return new ManageReferralDto(r.getId(), r.getReferrerId(), referrer == null ? null : referrer.getFullName(),
                    referrer == null ? null : referrer.getUserCode(), r.getReferredId(), referred == null ? null : referred.getFullName(),
                    referred == null ? null : referred.getStatus(), r.getStatus(), r.getRewardDays(), r.getCreatedAt(), r.getRewardedAt());
        }).toList());
    }

    @Transactional(readOnly = true)
    public SummaryDto summary() {
        requireFeature();
        long total = 0;
        long pending = 0;
        long daysGiven = 0;
        for (Object[] row : referralRepository.countByStatus()) {
            long count = ((Number) row[1]).longValue();
            total += count;
            if (row[0] == MemberReferral.Status.PENDING) pending = count;
            daysGiven += ((Number) row[2]).longValue();
        }
        return new SummaryDto(rewardDays(ownGym()), total, pending, total - pending, daysGiven);
    }

    @Transactional
    @Audited(action = "REFERRAL_SETTINGS_UPDATED", targetType = "GYM",
            details = "{rewardDays: #request.rewardDays()}")
    public SummaryDto updateSettings(SettingsRequest request) {
        requireFeature();
        ownGym().setReferralRewardDays(request.rewardDays());
        return summary();
    }

    private void requireFeature() {
        planFeatureGuard.require(TenantContext.getGymId(), PlanFeature.REFERRALS);
    }

    private Gym ownGym() {
        Long gymId = TenantContext.getGymId();
        return (gymId == null ? Optional.<Gym>empty() : gymRepository.findById(gymId))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
    }

    private static int rewardDays(Gym gym) {
        return gym.getReferralRewardDays() == null ? 0 : gym.getReferralRewardDays();
    }

    private Map<Long, String> names(List<Long> ids) {
        return userRepository.findAllById(ids).stream().filter(u -> u.getFullName() != null)
                .collect(Collectors.toMap(User::getId, User::getFullName));
    }

    /** "Rahul S." from "Rahul Sharma": enough for the referrer, no more. */
    static String shortName(String fullName) {
        if (fullName == null || fullName.isBlank()) return null;
        String[] parts = fullName.trim().split("\\s+");
        return parts.length == 1 ? parts[0] : parts[0] + " " + parts[parts.length - 1].charAt(0) + ".";
    }

    private String newCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder code = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) code.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
            if (userRepository.findByReferralCode(code.toString()).isEmpty()) return code.toString();
        }
        throw new IllegalStateException("Could not create a unique referral code");
    }

}
