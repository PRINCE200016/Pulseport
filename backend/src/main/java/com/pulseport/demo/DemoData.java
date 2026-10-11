package com.pulseport.demo;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.CodeGenerator;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.MemberQrTokens;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.health.CalorieEngine;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.health.WeightLog;
import com.pulseport.health.WeightLogRepository;
import com.pulseport.health.WorkoutLog;
import com.pulseport.health.WorkoutLogRepository;
import com.pulseport.health.WorkoutType;
import com.pulseport.health.WorkoutTypeRepository;
import com.pulseport.member.FitnessGoal;
import com.pulseport.member.Gender;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.MemberProfileRepository;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.platform.SubscriptionPlanRepository;
import com.pulseport.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Demo data for frontend development and demos (M4.4): 2 gyms, 3 branches, owners, branch admins,
 * membership plans, 30 members with memberships in every state, and 30 days of activity.
 *
 * <p>Never in production: the bean does not exist in the prod profile and {@link #seed()} checks
 * the active profiles again. Running it twice changes nothing (the demo owner email is the marker).
 * Every demo account uses {@link #PASSWORD}.</p>
 */
@Component
@Profile("!prod")
@RequiredArgsConstructor
@Slf4j
public class DemoData {

    public static final String PASSWORD = "Demo@Pulse2026";
    static final String MARKER_EMAIL = "owner@irontemple.demo";
    static final int MEMBERS = 30;
    static final int DAYS_OF_LOGS = 30;
    private static final String[] FIRST = {"Aarav", "Diya", "Kabir", "Ananya", "Rohan", "Isha", "Vivaan", "Meera", "Arjun",
            "Sara", "Reyansh", "Kavya", "Aditya", "Pooja", "Ishaan", "Nisha", "Vihaan", "Tara", "Kunal", "Riya"};
    private static final String[] LAST = {"Sharma", "Patil", "Iyer", "Reddy", "Khan", "Joshi", "Nair", "Gupta", "Kulkarni", "Das"};

    private final Environment environment;
    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final GymSubscriptionRepository gymSubscriptionRepository;
    private final MembershipPlanRepository membershipPlanRepository;
    private final MemberMembershipRepository memberMembershipRepository;
    private final WorkoutTypeRepository workoutTypeRepository;
    private final DailyHealthLogRepository dailyHealthLogRepository;
    private final WorkoutLogRepository workoutLogRepository;
    private final WeightLogRepository weightLogRepository;
    private final CodeGenerator codeGenerator;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    /** @return true if data was created, false if it already existed */
    @Transactional
    public boolean seed() {
        if (environment.matchesProfiles("prod")) {
            throw new IllegalStateException("Demo data must never be loaded in production");
        }
        if (userRepository.existsByEmailIgnoreCase(MARKER_EMAIL)) {
            log.info("Demo data already present; nothing to do");
            return false;
        }
        Random random = new Random(42);
        String passwordHash = passwordEncoder.encode(PASSWORD);
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of("Asia/Kolkata")));
        Instant now = Instant.now(clock);

        SubscriptionPlan pro = subscriptionPlanRepository.save(SubscriptionPlan.builder().name("Demo Pro " + today)
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("2499.00")).maxBranches(3).maxMembers(500)
                .aiBuddyEnabled(true).aiDailyLimitPerMember(20).build());

        Gym ironTemple = gym("Iron Temple", "Pune", "Maharashtra", MARKER_EMAIL, pro, today, today.plusDays(20), now);
        Gym shakti = gym("Shakti Fitness", "Bhopal", "Madhya Pradesh", "owner@shakti.demo", pro, today, today.plusDays(4), now);
        Branch kothrud = branch(ironTemple, "Kothrud", "Pune");
        Branch baner = branch(ironTemple, "Baner", "Pune");
        Branch arera = branch(shakti, "Arera Colony", "Bhopal");

        staff(ironTemple, null, Role.GYM_OWNER, "Asha Kulkarni", MARKER_EMAIL, passwordHash, now);
        staff(shakti, null, Role.GYM_OWNER, "Vikram Singh", "owner@shakti.demo", passwordHash, now);
        staff(ironTemple, kothrud, Role.BRANCH_ADMIN, "Neha Joshi", "kothrud@irontemple.demo", passwordHash, now);
        staff(ironTemple, baner, Role.BRANCH_ADMIN, "Rahul Deshmukh", "baner@irontemple.demo", passwordHash, now);
        staff(shakti, arera, Role.BRANCH_ADMIN, "Priya Tiwari", "arera@shakti.demo", passwordHash, now);

        MembershipPlan ironMonthly = plan(ironTemple, null, "Monthly", 30, "1500.00");
        MembershipPlan ironQuarterly = plan(ironTemple, null, "Quarterly", 90, "4000.00");
        MembershipPlan kothrudGold = plan(ironTemple, kothrud, "Kothrud Gold 6 Months", 180, "7500.00");
        MembershipPlan shaktiMonthly = plan(shakti, null, "Monthly", 30, "1200.00");

        List<WorkoutType> types = workoutTypeRepository.findByActiveTrueOrderByNameAsc();
        Branch[] branches = {kothrud, kothrud, baner, arera};
        List<User> members = new ArrayList<>();
        for (int i = 0; i < MEMBERS; i++) {
            Branch branch = branches[i % branches.length];
            Gym gym = branch.getGymId().equals(ironTemple.getId()) ? ironTemple : shakti;
            String first = FIRST[i % FIRST.length];
            String last = LAST[(i * 7) % LAST.length];
            User member = userRepository.save(User.builder().role(Role.MEMBER).gymId(gym.getId()).branchId(branch.getId())
                    .userCode(codeGenerator.nextMemberCode(gym.getId(), gym.getGymCode()))
                    .fullName(first + " " + last).email((first + "." + last + i).toLowerCase() + "@member.demo")
                    .phone("98" + String.format("%08d", 10_000_000 + i * 7919)).passwordHash(passwordHash)
                    .status(i == MEMBERS - 1 ? "PENDING" : "ACTIVE").approvedAt(i == MEMBERS - 1 ? null : now).createdAt(now).build());
            memberProfileRepository.save(MemberProfile.builder().userId(member.getId()).gymId(gym.getId()).branchId(branch.getId())
                    .gender(i % 3 == 0 ? Gender.FEMALE : Gender.MALE).dateOfBirth(LocalDate.of(1985 + i % 20, 1 + i % 12, 1 + i % 28))
                    .heightCm(new BigDecimal(155 + i % 30)).fitnessGoal(FitnessGoal.values()[i % 3])
                    .healthDataConsent(i % 5 != 4).consentAt(i % 5 != 4 ? now : null).createdAt(now).build());
            if (i == MEMBERS - 1) {
                continue; // one pending registration for the approvals screen
            }
            MembershipPlan plan = gym == shakti ? shaktiMonthly : branch == kothrud && i % 4 == 0 ? kothrudGold
                    : i % 2 == 0 ? ironMonthly : ironQuarterly;
            // Spread end dates: expired, ending today, this week, later
            int endOffset = new int[]{-5, 0, 2, 6, 15, 40}[i % 6];
            LocalDate end = today.plusDays(endOffset);
            memberMembershipRepository.save(MemberMembership.builder().gymId(gym.getId()).branchId(branch.getId())
                    .memberId(member.getId()).planId(plan.getId()).startDate(end.minusDays(plan.getDurationDays() - 1L)).endDate(end)
                    .status(MembershipStatus.ACTIVE).amount(plan.getPrice()).notes("Demo").createdAt(now).build());
            members.add(member);
        }

        for (User member : members) {
            if (memberProfileRepository.findById(member.getId()).map(p -> !Boolean.TRUE.equals(p.getHealthDataConsent())).orElse(true)) {
                continue;
            }
            BigDecimal weight = new BigDecimal(60 + random.nextInt(30));
            weightLogRepository.save(WeightLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                    .logDate(today.minusDays(DAYS_OF_LOGS - 1L)).weightKg(weight).createdAt(now).build());
            for (int d = DAYS_OF_LOGS - 1; d >= 0; d--) {
                if (random.nextInt(10) < 3) {
                    continue; // about 70% of days logged
                }
                LocalDate date = today.minusDays(d);
                int steps = 3000 + random.nextInt(9000);
                List<WorkoutLog> workouts = new ArrayList<>();
                if (random.nextBoolean()) {
                    WorkoutType type = types.get(random.nextInt(types.size()));
                    int minutes = 20 + random.nextInt(50);
                    workouts.add(workoutLogRepository.save(WorkoutLog.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                            .memberId(member.getId()).logDate(date).workoutTypeId(type.getId()).durationMinutes((short) minutes)
                            .caloriesBurned(CalorieEngine.workoutCalories(type.getMetValue(), weight, minutes)).createdAt(now).build()));
                }
                dailyHealthLogRepository.save(DailyHealthLog.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                        .memberId(member.getId()).logDate(date).steps(steps).sleepMinutes(330 + random.nextInt(180))
                        .waterGlasses((short) (3 + random.nextInt(8))).totalCaloriesBurned(CalorieEngine.dailyTotal(steps, weight, workouts))
                        .createdAt(now).build());
            }
        }
        log.info("Demo data created: 2 gyms, 3 branches, {} members. Sign in as {} (owner), kothrud@irontemple.demo "
                + "(branch admin) or any *@member.demo member, password {}", MEMBERS, MARKER_EMAIL, PASSWORD);
        return true;
    }

    private Gym gym(String name, String city, String state, String email, SubscriptionPlan plan, LocalDate today, LocalDate paidUntil,
                    Instant now) {
        Gym gym = gymRepository.save(Gym.builder().name(name).ownerName(name + " Owner").email(email).phone("9876500000")
                .city(city).state(state).status(GymStatus.ACTIVE).approvedAt(now).createdAt(now).build());
        gym.setGymCode(codeGenerator.nextGymCode());
        gymRepository.save(gym);
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(paidUntil.minusDays(29)).endDate(paidUntil).graceEndDate(paidUntil.plusDays(7))
                .status(SubscriptionStatus.ACTIVE).amountPaid(plan.getPrice()).paymentNote("Demo").createdAt(now).build());
        return gym;
    }

    private Branch branch(Gym gym, String name, String city) {
        return branchRepository.save(Branch.builder().gymId(gym.getId()).name(name).city(city).address("Main Road, " + city)
                .branchCode(codeGenerator.nextBranchCode(gym.getId(), gym.getGymCode())).status(BranchStatus.ACTIVE)
                .memberQrToken(MemberQrTokens.newToken()).attendanceEnabled(false).build());
    }

    private void staff(Gym gym, Branch branch, Role role, String name, String email, String passwordHash, Instant now) {
        userRepository.save(User.builder().role(role).gymId(gym.getId()).branchId(branch == null ? null : branch.getId())
                .fullName(name).email(email).phone("9" + String.format("%09d", Math.abs(email.hashCode()) % 1_000_000_000))
                .passwordHash(passwordHash).status("ACTIVE").approvedAt(now).createdAt(now).build());
    }

    private MembershipPlan plan(Gym gym, Branch branch, String name, int days, String price) {
        return membershipPlanRepository.save(MembershipPlan.builder().gymId(gym.getId()).branchId(branch == null ? null : branch.getId())
                .accessType(branch == null ? AccessType.ALL_BRANCHES : AccessType.SINGLE_BRANCH).name(name).durationDays(days)
                .price(new BigDecimal(price)).build());
    }
}
