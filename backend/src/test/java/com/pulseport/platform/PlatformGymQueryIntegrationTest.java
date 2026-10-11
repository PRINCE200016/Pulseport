package com.pulseport.platform;

import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PlatformGymQueryIntegrationTest extends IntegrationTestSupport {

    private static final String GYMS = "/api/v1/platform/gyms";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;

    private String adminToken;
    private String city;
    private SubscriptionPlan plan;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
        city = unique("City");
        plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Gold"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("1999.00")).maxBranches(4).maxMembers(250).build());
    }

    // ── List ──────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("city filter is exact and case-insensitive; combined with status")
    void cityAndStatusFilters() throws Exception {
        Gym active = gymInCity("Iron Temple", GymStatus.ACTIVE);
        Gym pending = gymInCity("Flex Studio", GymStatus.PENDING);
        Gym blocked = gymInCity("Core Club", GymStatus.BLOCKED);

        list("city", city.toUpperCase())
                .andExpect(jsonPath("$.data.totalItems").value(3))
                .andExpect(jsonPath("$.data.items[*].id").value(containsInAnyOrder(
                        active.getId().intValue(), pending.getId().intValue(), blocked.getId().intValue())));
        list("city", city, "status", "PENDING")
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(pending.getId()));
    }

    @Test
    @DisplayName("search matches name, owner email or gym code; LIKE wildcards in the input are literal")
    void search() throws Exception {
        Gym target = gymInCity("Thunder Fitness Pune", GymStatus.ACTIVE);
        target.setGymCode("GYM" + (8000 + (int) (target.getId() % 1000)));
        gymRepository.save(target);
        gymInCity("Other Gym", GymStatus.ACTIVE);

        list("city", city, "search", "thunder fit").andExpect(jsonPath("$.data.totalItems").value(1));
        list("city", city, "search", target.getEmail().toUpperCase()).andExpect(jsonPath("$.data.totalItems").value(1));
        list("city", city, "search", target.getGymCode().toLowerCase()).andExpect(jsonPath("$.data.totalItems").value(1));
        list("city", city, "search", "%").andExpect(jsonPath("$.data.totalItems").value(0));
        list("city", city, "search", "_").andExpect(jsonPath("$.data.totalItems").value(0));
    }

    @Test
    @DisplayName("pagination metadata; plan name and paid-until come from the current subscription")
    void paginationAndPlan() throws Exception {
        Gym withPlan = gymInCity("Planned Gym", GymStatus.ACTIVE);
        subscription(withPlan, TODAY.minusDays(5), TODAY.plusDays(24));
        subscription(withPlan, TODAY.plusDays(25), TODAY.plusDays(54));
        gymInCity("Second Gym", GymStatus.ACTIVE);
        gymInCity("Third Gym", GymStatus.ACTIVE);

        list("city", city, "size", "1", "page", "1")
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.totalItems").value(3))
                .andExpect(jsonPath("$.data.totalPages").value(3));

        list("city", city, "search", "Planned Gym")
                .andExpect(jsonPath("$.data.items[0].currentPlanName").value(plan.getName()))
                .andExpect(jsonPath("$.data.items[0].paidUntil").value(TODAY.plusDays(54).toString()));
    }

    @Test
    @DisplayName("invalid status value -> 400")
    void invalidStatus() throws Exception {
        list("status", "SLEEPING").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    // ── Detail ────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("detail: owner, branches, usage against plan limits, current and upcoming subscription")
    void detail() throws Exception {
        Gym gym = gymInCity("Detail Gym", GymStatus.ACTIVE);
        User owner = createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null);
        Branch main = activeBranch(gym);
        Branch closed = createBranch(gym);
        closed.setStatus(BranchStatus.INACTIVE);
        branchRepository.save(closed);
        createUser(Role.MEMBER, gym.getId(), main.getId(), "ACTIVE", null);
        createUser(Role.MEMBER, gym.getId(), main.getId(), "ACTIVE", null);
        createUser(Role.MEMBER, gym.getId(), main.getId(), "PENDING", null);
        GymSubscription current = subscription(gym, TODAY.minusDays(10), TODAY.plusDays(19));
        GymSubscription upcoming = subscription(gym, TODAY.plusDays(20), TODAY.plusDays(49));

        mockMvc.perform(get(GYMS + "/{id}", gym.getId()).header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value(gym.getName()))
                .andExpect(jsonPath("$.data.timezone").value("Asia/Kolkata"))
                .andExpect(jsonPath("$.data.owner.id").value(owner.getId()))
                .andExpect(jsonPath("$.data.owner.email").value(owner.getEmail()))
                .andExpect(jsonPath("$.data.branches.length()").value(2))
                .andExpect(jsonPath("$.data.usage.activeBranches").value(1))
                .andExpect(jsonPath("$.data.usage.maxBranches").value(4))
                .andExpect(jsonPath("$.data.usage.activeMembers").value(2))
                .andExpect(jsonPath("$.data.usage.maxMembers").value(250))
                .andExpect(jsonPath("$.data.currentSubscription.id").value(current.getId()))
                .andExpect(jsonPath("$.data.currentSubscription.planName").value(plan.getName()))
                .andExpect(jsonPath("$.data.upcomingSubscription.id").value(upcoming.getId()))
                .andExpect(jsonPath("$.data.paidUntil").value(TODAY.plusDays(49).toString()));
    }

    @Test
    @DisplayName("detail of a pending gym has no subscription or limits; unknown gym -> 404")
    void detailPendingAndNotFound() throws Exception {
        Gym gym = gymInCity("Pending Gym", GymStatus.PENDING);
        mockMvc.perform(get(GYMS + "/{id}", gym.getId()).header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.currentSubscription").doesNotExist())
                .andExpect(jsonPath("$.data.usage.maxBranches").doesNotExist());

        mockMvc.perform(get(GYMS + "/{id}", Long.MAX_VALUE).header("Authorization", adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("a Gym Owner cannot list gyms or read any gym detail, including their own")
    void roles() throws Exception {
        Gym gym = gymInCity("Owner Gym", GymStatus.ACTIVE);
        String ownerToken = bearer(accessTokenFor(createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null)));

        mockMvc.perform(get(GYMS).header("Authorization", ownerToken)).andExpect(status().isForbidden());
        mockMvc.perform(get(GYMS + "/{id}", gym.getId()).header("Authorization", ownerToken))
                .andExpect(status().isForbidden());
    }

    // ── helpers ───────────────────────────────────────────────────────────────────

    private Gym gymInCity(String name, GymStatus status) {
        Gym gym = createGym(status);
        gym.setName(name + " " + unique(""));
        gym.setCity(city);
        return gymRepository.save(gym);
    }

    private Branch activeBranch(Gym gym) {
        Branch branch = createBranch(gym);
        branch.setStatus(BranchStatus.ACTIVE);
        return branchRepository.save(branch);
    }

    private GymSubscription subscription(Gym gym, LocalDate start, LocalDate end) {
        return gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(start).endDate(end).graceEndDate(end.plusDays(7)).status(SubscriptionStatus.ACTIVE).build());
    }

    private ResultActions list(String... params) throws Exception {
        var request = get(GYMS).header("Authorization", adminToken);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }
}
