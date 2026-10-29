package com.pulseport.member;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * The signed-in member for /me endpoints (D4: always the caller's own data, never an id from the
 * request). Also the member's "today" in the gym's timezone and the health-data consent check (D17).
 */
@Component
@RequiredArgsConstructor
public class CurrentMember {

    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final GymRepository gymRepository;
    private final Clock clock;

    public User user() {
        Long userId = TenantContext.getUserId();
        User user = userId == null ? null : userRepository.findById(userId).orElse(null);
        if (user == null || user.getRole() != Role.MEMBER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Only members have a member profile");
        }
        return user;
    }

    /** The stored profile, or unsaved defaults for accounts that have none yet. */
    public MemberProfile profileOrDefault(User member) {
        return memberProfileRepository.findById(member.getId()).orElseGet(() -> MemberProfile.builder()
                .userId(member.getId()).gymId(member.getGymId()).branchId(member.getBranchId()).build());
    }

    /** The profile, created with defaults if missing. Call inside a write transaction. */
    public MemberProfile ensureProfile(User member) {
        return memberProfileRepository.findById(member.getId()).orElseGet(() -> memberProfileRepository.save(
                MemberProfile.builder().userId(member.getId()).gymId(member.getGymId()).branchId(member.getBranchId())
                        .createdAt(Instant.now(clock)).build()));
    }

    public LocalDate today(User member) {
        return LocalDate.now(clock.withZone(zone(member)));
    }

    /** The member's gym timezone (Asia/Kolkata when the gym has none). */
    public ZoneId zone(User member) {
        return ZoneId.of(gymRepository.findById(member.getGymId()).map(Gym::getTimezone).orElse("Asia/Kolkata"));
    }

    /** D17: logging health data needs the member's consent. */
    public void requireHealthConsent(MemberProfile profile) {
        if (!Boolean.TRUE.equals(profile.getHealthDataConsent())) {
            throw new BusinessException(ErrorCode.CONSENT_REQUIRED,
                    "Accept the health data consent in Settings before logging your activity.",
                    List.of(new ApiResponse.FieldErrorItem("healthDataConsent", "Consent is required to log health data")));
        }
    }
}
