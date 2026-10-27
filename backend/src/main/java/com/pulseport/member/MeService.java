package com.pulseport.member;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.buddy.BuddyMessageService;
import com.pulseport.common.PlanBenefits;
import com.pulseport.gym.BranchAddresses;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.health.StreakEngine;
import com.pulseport.health.WorkoutLog;
import com.pulseport.health.WorkoutLogRepository;
import com.pulseport.member.dto.GoalsDto;
import com.pulseport.member.dto.HomeDto;
import com.pulseport.member.dto.MeProfileDto;
import com.pulseport.member.dto.MyMembershipDto;
import com.pulseport.member.dto.MySettingsRequest;
import com.pulseport.member.dto.UpdateMyProfileRequest;
import com.pulseport.branding.GymPage;
import com.pulseport.branding.GymPageRepository;
import com.pulseport.membership.FreezeService;
import com.pulseport.membership.MemberCoverage;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipService;
import com.pulseport.membership.MembershipState;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.membership.dto.FreezeDtos.FreezeDto;
import com.pulseport.membership.dto.MembershipDto;
import com.pulseport.notification.NotificationService;
import com.pulseport.security.AccountStateCache;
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

/** The member's own profile, settings, goals, membership and Home screen (spec 9.8, D4). */
@Service
@RequiredArgsConstructor
public class MeService {

    private final CurrentMember currentMember;
    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final MemberMembershipRepository memberMembershipRepository;
    private final MembershipService membershipService;
    private final FreezeService freezeService;
    private final DailyHealthLogRepository dailyRepository;
    private final WorkoutLogRepository workoutRepository;
    private final AccountStateCache accountStateCache;
    private final NotificationService notificationService;
    private final BuddyMessageService buddyMessages;
    private final GymPageRepository gymPageRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public MeProfileDto profile() {
        User member = currentMember.user();
        return profileDto(member, currentMember.profileOrDefault(member));
    }

    @Transactional
    public MeProfileDto updateProfile(UpdateMyProfileRequest request) {
        User member = currentMember.user();
        member.setFullName(request.fullName().trim());
        member.setPhone(request.phone());
        userRepository.save(member);
        MemberProfile profile = currentMember.ensureProfile(member);
        profile.setGender(request.gender());
        profile.setDateOfBirth(request.dateOfBirth());
        profile.setHeightCm(request.heightCm());
        profile.setFitnessGoal(request.fitnessGoal());
        profile.setEmergencyContact(request.emergencyContact() == null || request.emergencyContact().isBlank()
                ? null : request.emergencyContact().trim());
        profile.setUpdatedAt(Instant.now(clock));
        return profileDto(member, memberProfileRepository.save(profile));
    }

    @Transactional
    public MeProfileDto updateSettings(MySettingsRequest request) {
        User member = currentMember.user();
        Instant now = Instant.now(clock);
        if (request.uiLanguage() != null) {
            member.setUiLanguage(request.uiLanguage());
            userRepository.save(member);
            accountStateCache.evictUser(member.getId());
        }
        MemberProfile profile = currentMember.ensureProfile(member);
        if (request.buddyLanguage() != null) {
            profile.setBuddyLanguage(request.buddyLanguage());
        }
        if (request.buddyName() != null && !request.buddyName().isBlank()) {
            profile.setBuddyName(request.buddyName().trim());
        }
        if (request.healthDataConsent() != null && request.healthDataConsent() != Boolean.TRUE.equals(profile.getHealthDataConsent())) {
            profile.setHealthDataConsent(request.healthDataConsent());
            profile.setConsentAt(request.healthDataConsent() ? now : null);
        }
        if (request.aiConsent() != null && request.aiConsent() != Boolean.TRUE.equals(profile.getAiBuddyEnabled())) {
            profile.setAiBuddyEnabled(request.aiConsent());
            profile.setAiConsentAt(request.aiConsent() ? now : null);
        }
        profile.setUpdatedAt(now);
        return profileDto(member, memberProfileRepository.save(profile));
    }

    @Transactional(readOnly = true)
    public GoalsDto goals() {
        return goals(currentMember.profileOrDefault(currentMember.user()));
    }

    @Transactional
    public GoalsDto updateGoals(GoalsDto request) {
        MemberProfile profile = currentMember.ensureProfile(currentMember.user());
        profile.setStepGoal(request.stepGoal());
        profile.setSleepGoalMinutes(request.sleepGoalMinutes());
        profile.setWaterGoal(request.waterGoal());
        profile.setUpdatedAt(Instant.now(clock));
        return goals(memberProfileRepository.save(profile));
    }

    @Transactional(readOnly = true)
    public MyMembershipDto membership() {
        User member = currentMember.user();
        LocalDate today = currentMember.today(member);
        List<MemberMembership> all = memberMembershipRepository.findByMemberIdOrderByStartDateDescIdDesc(member.getId());
        Map<Long, String> plans = membershipService.planNames(all.stream().map(MemberMembership::getPlanId).toList());
        MemberCoverage coverage = MemberCoverage.of(all, today);
        MemberMembership upcoming = all.stream()
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE && m.getStartDate().isAfter(today))
                .min(Comparator.comparing(MemberMembership::getStartDate)).orElse(null);
        FreezeDto freeze = freezeService.currentOrNextDto(member.getId(), today).orElse(null);
        MembershipPlan currentPlan = coverage.current() == null ? null : membershipService.plan(coverage.current().getPlanId());
        MembershipDto current = coverage.current() == null ? null
                : membershipService.toDto(coverage.current(), plans.get(coverage.current().getPlanId()), today);
        return new MyMembershipDto(coverage.state(), coverage.paidUntil(),
                coverage.current() == null ? null : ChronoUnit.DAYS.between(today, coverage.paidUntil()), current,
                upcoming == null ? null : membershipService.toDto(upcoming, plans.get(upcoming.getPlanId()), today),
                all.stream().map(m -> membershipService.toDto(m, plans.get(m.getPlanId()), today)).toList(),
                currentPlan == null ? null : currentPlan.getDescription(),
                currentPlan == null ? List.of() : PlanBenefits.orEmpty(currentPlan.getBenefits()),
                freeze == null ? null : freeze.startDate(), freeze == null ? null : freeze.endDate());
    }

    @Transactional(readOnly = true)
    public HomeDto home() {
        User member = currentMember.user();
        MemberProfile profile = currentMember.profileOrDefault(member);
        LocalDate today = currentMember.today(member);
        DailyHealthLog log = dailyRepository.findByMemberIdAndLogDate(member.getId(), today).orElse(null);
        List<WorkoutLog> workouts = workoutRepository.findByMemberIdAndLogDateOrderByIdAsc(member.getId(), today);
        int workoutCalories = workouts.stream().mapToInt(WorkoutLog::getCaloriesBurned).sum();
        HomeDto.Today todayDto = new HomeDto.Today(log != null || !workouts.isEmpty(),
                log == null ? null : log.getSteps(), log == null ? null : log.getSleepMinutes(),
                log == null || log.getWaterGlasses() == null ? null : log.getWaterGlasses().intValue(),
                log == null ? workoutCalories : log.getTotalCaloriesBurned(),
                workouts.stream().mapToInt(WorkoutLog::getDurationMinutes).sum());

        List<MemberMembership> memberships = memberMembershipRepository.findByMemberIdOrderByStartDateDescIdDesc(member.getId());
        MemberCoverage coverage = MemberCoverage.of(memberships, today);
        String planName = coverage.current() == null ? null
                : membershipService.planNames(List.of(coverage.current().getPlanId())).get(coverage.current().getPlanId());
        // Renew on the same plan (D66/D71): the latest non-cancelled membership's plan, if still offered
        MembershipPlan renewPlan = memberships.stream().filter(m -> m.getStatus() != MembershipStatus.CANCELLED).findFirst()
                .map(m -> membershipService.plan(m.getPlanId()))
                .filter(p -> Boolean.TRUE.equals(p.getActive())).orElse(null);
        HomeDto.Membership membershipDto = new HomeDto.Membership(coverage.state(), coverage.paidUntil(),
                coverage.current() == null ? null : ChronoUnit.DAYS.between(today, coverage.paidUntil()), planName,
                coverage.state() != MembershipState.ACTIVE, renewPlan == null ? null : renewPlan.getName(),
                renewPlan == null ? null : renewPlan.getPrice());

        LocalDate lastLogged = dailyRepository.findLastLogDate(member.getId());
        int streak = StreakEngine.currentAsOf(profile.getCurrentStreak(), lastLogged, today);
        return new HomeDto(member.getId(), member.getFullName(), member.getUserCode(), gymName(member), branchName(member), today,
                todayDto, goals(profile), Boolean.TRUE.equals(profile.getHealthDataConsent()), membershipDto,
                (int) notificationService.unreadCount(member.getId()), streak,
                buddyMessages.home(member, profile, today, log, workouts.size(), streak, lastLogged), contact(member));
    }

    private HomeDto.Contact contact(User member) {
        String branchPhone = member.getBranchId() == null ? null
                : branchRepository.findById(member.getBranchId()).map(Branch::getPhone).orElse(null);
        String phone = branchPhone != null ? branchPhone : gymRepository.findById(member.getGymId()).map(Gym::getPhone).orElse(null);
        String whatsapp = gymPageRepository.findById(member.getGymId()).map(GymPage::getWhatsapp).orElse(null);
        return new HomeDto.Contact(phone, whatsapp);
    }

    private MeProfileDto profileDto(User member, MemberProfile p) {
        Branch branch = member.getBranchId() == null ? null : branchRepository.findById(member.getBranchId()).orElse(null);
        return new MeProfileDto(member.getId(), member.getUserCode(), member.getFullName(), member.getEmail(), member.getPhone(),
                member.getUiLanguage(), member.getGymId(), gymName(member), member.getBranchId(), branch == null ? null : branch.getName(),
                p.getGender(), p.getDateOfBirth(), p.getHeightCm(), p.getFitnessGoal(), p.getEmergencyContact(), goals(p),
                p.getCurrentStreak(), p.getLongestStreak(), Boolean.TRUE.equals(p.getHealthDataConsent()), p.getConsentAt(),
                Boolean.TRUE.equals(p.getAiBuddyEnabled()), p.getAiConsentAt(), p.getBuddyName(), p.getBuddyLanguage(),
                branch == null ? null : branchLocation(branch));
    }

    private static MeProfileDto.BranchLocation branchLocation(Branch branch) {
        String address = BranchAddresses.full(branch);
        return new MeProfileDto.BranchLocation(address, branch.getLatitude(), branch.getLongitude(),
                branch.getMapUrl());
    }

    private static GoalsDto goals(MemberProfile p) {
        return new GoalsDto(p.getStepGoal(), p.getSleepGoalMinutes(), p.getWaterGoal());
    }

    private String gymName(User member) {
        return gymRepository.findById(member.getGymId()).map(Gym::getName).orElse(null);
    }

    private String branchName(User member) {
        return member.getBranchId() == null ? null : branchRepository.findById(member.getBranchId()).map(Branch::getName).orElse(null);
    }
}
