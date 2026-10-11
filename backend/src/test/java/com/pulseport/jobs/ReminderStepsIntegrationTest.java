package com.pulseport.jobs;

import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.notification.Notification;
import com.pulseport.notification.NotificationRepository;
import com.pulseport.notification.NotificationType;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** M4.2: reminders at 15/7/1 and 7/3/1 days, membership expiry, all exactly once. Far-future dates isolate the run. */
class ReminderStepsIntegrationTest extends IntegrationTestSupport {

    @Autowired private DailyJobService dailyJobService;
    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private MembershipPlanRepository membershipPlanRepository;
    @Autowired private MemberMembershipRepository memberMembershipRepository;
    @Autowired private NotificationRepository notificationRepository;

    private LocalDate day;
    private TenantFixture fx;
    private MembershipPlan plan;

    @BeforeEach
    void setUp() {
        clearInvocations(emailService);
        day = LocalDate.of(2060, 1, 1).plusDays(ThreadLocalRandom.current().nextInt(0, 20_000));
        fx = createTenantFixture();
        plan = membershipPlanRepository.save(MembershipPlan.builder().gymId(fx.gymA().gym().getId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(BigDecimal.TEN).build());
    }

    private void subscription(Gym gym, LocalDate start, LocalDate end) {
        SubscriptionPlan subscriptionPlan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(5).build());
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(subscriptionPlan.getId())
                .startDate(start).endDate(end).graceEndDate(end.plusDays(7)).status(SubscriptionStatus.ACTIVE)
                .amountPaid(BigDecimal.ONE).build());
    }

    private MemberMembership membership(User member, LocalDate start, LocalDate end) {
        return memberMembershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(start).endDate(end).status(MembershipStatus.ACTIVE).build());
    }

    private List<Notification> of(User user, NotificationType type) {
        return notificationRepository.findByUserId(user.getId(), PageRequest.of(0, 50)).getContent().stream()
                .filter(n -> n.getType() == type).toList();
    }

    @Test
    @DisplayName("subscription reminders: 7 days, then caught up at 1 day, each exactly once; renewed gyms are not reminded")
    void subscriptionReminders() {
        Gym gym = fx.gymA().gym();
        subscription(gym, day.minusDays(23), day.plusDays(7));
        Gym renewed = fx.gymB().gym();
        subscription(renewed, day.minusDays(23), day.plusDays(7));
        subscription(renewed, day.plusDays(8), day.plusDays(37));

        dailyJobService.runDailyJob(day);
        dailyJobService.runDailyJob(day);                  // same day again: already ran
        dailyJobService.runDailyJob(day.plusDays(1));      // 6 days left: still the 7-day reminder
        assertThat(of(fx.gymA().owner(), NotificationType.GYM_SUBSCRIPTION_EXPIRY))
                .extracting(Notification::getTitle).containsExactly("Subscription ends in 7 days");
        verify(emailService, times(1)).sendNotification(eq(fx.gymA().owner().getEmail()), eq("Subscription ends in 7 days"), anyString());

        dailyJobService.runDailyJob(day.plusDays(6));      // 1 day left
        assertThat(of(fx.gymA().owner(), NotificationType.GYM_SUBSCRIPTION_EXPIRY)).hasSize(2);
        assertThat(of(fx.gymB().owner(), NotificationType.GYM_SUBSCRIPTION_EXPIRY)).isEmpty();
        assertThat(gymRepository.findById(gym.getId()).orElseThrow().getStatus()).isEqualTo(GymStatus.ACTIVE);
    }

    @Test
    @DisplayName("membership reminders reach the member (email) and the branch admins (in-app), once per threshold")
    void membershipReminders() {
        User ending = fx.gymA().branch1().members().get(0);
        User renewed = fx.gymA().branch1().members().get(1);
        User inactive = fx.gymA().branch1().members().get(2);
        membership(ending, day.minusDays(27), day.plusDays(3));
        membership(renewed, day.minusDays(27), day.plusDays(3));
        membership(renewed, day.plusDays(4), day.plusDays(33));
        membership(inactive, day.minusDays(27), day.plusDays(3));
        inactive.setStatus("INACTIVE");
        userRepository.save(inactive);

        dailyJobService.runDailyJob(day);
        dailyJobService.runDailyJob(day.plusDays(1));      // 2 days left: still the 3-day threshold
        assertThat(of(ending, NotificationType.MEMBERSHIP_EXPIRY)).extracting(Notification::getTitle)
                .containsExactly("Membership ends in 3 days");
        assertThat(of(ending, NotificationType.MEMBERSHIP_EXPIRY).get(0).getSentVia()).isEqualTo(Notification.Channel.BOTH);
        assertThat(of(fx.gymA().branch1().admin(), NotificationType.MEMBERSHIP_EXPIRY)).hasSize(1);
        assertThat(of(fx.gymA().branch2().admin(), NotificationType.MEMBERSHIP_EXPIRY)).isEmpty();
        assertThat(of(renewed, NotificationType.MEMBERSHIP_EXPIRY)).isEmpty();
        assertThat(of(inactive, NotificationType.MEMBERSHIP_EXPIRY)).isEmpty();

        dailyJobService.runDailyJob(day.plusDays(3));      // ends today: the 1-day threshold
        assertThat(of(ending, NotificationType.MEMBERSHIP_EXPIRY)).hasSize(2);
        verify(emailService, times(2)).sendNotification(eq(ending.getEmail()), anyString(), anyString());
    }

    @Test
    @DisplayName("ended memberships become EXPIRED; the member is told unless still covered by a renewal")
    void membershipExpiry() {
        User lapsed = fx.gymA().branch1().members().get(0);
        User renewed = fx.gymA().branch1().members().get(1);
        MemberMembership lapsedOne = membership(lapsed, day.minusDays(30), day.minusDays(1));
        MemberMembership renewedOld = membership(renewed, day.minusDays(30), day.minusDays(1));
        membership(renewed, day, day.plusDays(29));
        MemberMembership endsToday = membership(fx.gymA().branch1().members().get(2), day.minusDays(29), day);

        dailyJobService.runDailyJob(day);
        dailyJobService.runDailyJob(day);                  // already ran

        assertThat(memberMembershipRepository.findById(lapsedOne.getId()).orElseThrow().getStatus()).isEqualTo(MembershipStatus.EXPIRED);
        assertThat(memberMembershipRepository.findById(renewedOld.getId()).orElseThrow().getStatus()).isEqualTo(MembershipStatus.EXPIRED);
        assertThat(memberMembershipRepository.findById(endsToday.getId()).orElseThrow().getStatus()).isEqualTo(MembershipStatus.ACTIVE);
        assertThat(of(lapsed, NotificationType.MEMBERSHIP_EXPIRED)).hasSize(1);
        assertThat(of(renewed, NotificationType.MEMBERSHIP_EXPIRED)).isEmpty();
        verify(emailService, never()).sendNotification(eq(lapsed.getEmail()), eq("Membership expired"), anyString());

        dailyJobService.runDailyJob(day.plusDays(1));
        assertThat(of(lapsed, NotificationType.MEMBERSHIP_EXPIRED)).hasSize(1);
    }
}
