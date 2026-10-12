package com.pulseport.jobs;

import com.pulseport.attendance.Attendance;
import com.pulseport.attendance.AttendanceRepository;
import com.pulseport.auth.User;
import com.pulseport.buddy.BuddyCategory;
import com.pulseport.buddy.BuddyMessageTemplateRepository;
import com.pulseport.common.PlatformTime;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.member.BuddyLanguage;
import com.pulseport.notification.Announcement;
import com.pulseport.notification.AnnouncementRepository;
import com.pulseport.notification.Notification;
import com.pulseport.notification.NotificationRepository;
import com.pulseport.notification.NotificationType;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M5.4: inactive members (staff list, dashboard count, comeback nudge step) and the announcement purge step. */
class RetentionStepsIntegrationTest extends IntegrationTestSupport {

    @Autowired private InactivityNudgeStep inactivityNudgeStep;
    @Autowired private PurgeExpiredAnnouncementsStep purgeExpiredAnnouncementsStep;
    @Autowired private DailyHealthLogRepository dailyHealthLogRepository;
    @Autowired private AttendanceRepository attendanceRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private AnnouncementRepository announcementRepository;
    @Autowired private Clock clock;
    @Autowired private BuddyMessageTemplateRepository buddyTemplateRepository;

    private TenantFixture fx;
    private LocalDate today;
    private User idle;        // gym A branch 1: joined 10 days ago, nothing since
    private User logger;      // gym A branch 1: logged 2 days ago
    private User visitor;     // gym A branch 1: checked in 3 days ago
    private User idle2;       // gym A branch 2: joined 10 days ago, nothing since
    private User idleBlocked; // gym B (blocked later): joined 10 days ago

    @BeforeEach
    void setUp() {
        fx = createTenantFixture();
        today = PlatformTime.today(clock);
        Instant tenDaysAgo = Instant.now().minus(Duration.ofDays(10));
        idle = joined(fx.gymA().branch1().members().get(0), tenDaysAgo);
        logger = joined(fx.gymA().branch1().members().get(1), tenDaysAgo);
        visitor = joined(fx.gymA().branch1().members().get(2), tenDaysAgo);
        idle2 = joined(fx.gymA().branch2().members().get(0), tenDaysAgo);
        idleBlocked = joined(fx.gymB().branch1().members().get(0), tenDaysAgo);
        log(logger, today.minusDays(2));
        attendanceRepository.save(Attendance.builder().gymId(visitor.getGymId()).branchId(visitor.getBranchId())
                .memberId(visitor.getId()).checkInAt(Instant.now().minus(Duration.ofDays(3))).build());
    }

    private User joined(User member, Instant approvedAt) {
        member.setApprovedAt(approvedAt);
        member.setCreatedAt(approvedAt);
        return userRepository.save(member);
    }

    private void log(User member, LocalDate date) {
        dailyHealthLogRepository.save(DailyHealthLog.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).logDate(date).steps(5000).build());
    }

    private ResultActions inactive(User staff, String query) throws Exception {
        return mockMvc.perform(get("/api/v1/manage/inactive-members" + query).header("Authorization", bearer(accessTokenFor(staff))));
    }

    private List<Notification> nudges(User member) {
        return notificationRepository.findByUserId(member.getId(), PageRequest.of(0, 50)).getContent().stream()
                .filter(n -> n.getType() == NotificationType.INACTIVITY_NUDGE).toList();
    }

    @Test
    @DisplayName("staff list: no log and no check-in for 7 days; scoped to the branch admin's branch and the owner's gym")
    void staffList() throws Exception {
        inactive(fx.gymA().branch1().admin(), "").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].id", containsInAnyOrder(idle.getId().intValue())))
                .andExpect(jsonPath("$.data.items[0].daysInactive").value(10))
                .andExpect(jsonPath("$.data.items[0].lastActiveDate").value(today.minusDays(10).toString()));
        inactive(fx.gymA().branch1().admin(), "?branchId=" + fx.gymA().branch2().branch().getId())
                .andExpect(jsonPath("$.data.items[*].id", containsInAnyOrder(idle.getId().intValue())));
        inactive(fx.gymA().owner(), "").andExpect(jsonPath("$.data.items[*].id",
                containsInAnyOrder(idle.getId().intValue(), idle2.getId().intValue())));
        inactive(fx.gymA().owner(), "?branchId=" + fx.gymA().branch2().branch().getId())
                .andExpect(jsonPath("$.data.items[*].id", containsInAnyOrder(idle2.getId().intValue())));
        inactive(fx.gymA().owner(), "?days=2").andExpect(jsonPath("$.data.items[*].id",
                containsInAnyOrder(idle.getId().intValue(), idle2.getId().intValue(), visitor.getId().intValue())));
        inactive(fx.gymB().owner(), "").andExpect(jsonPath("$.data.items[*].id", not(hasItem(idle.getId().intValue()))));
        inactive(fx.gymA().owner(), "?days=0").andExpect(status().isBadRequest());
        inactive(idle, "").andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/manage/dashboard").header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().admin()))))
                .andExpect(jsonPath("$.data.inactiveMembers").value(1));
        mockMvc.perform(get("/api/v1/manage/dashboard").header("Authorization", bearer(accessTokenFor(fx.gymA().owner()))))
                .andExpect(jsonPath("$.data.inactiveMembers").value(2));
    }

    @Test
    @DisplayName("nudge step: once per inactive stretch, in-app only; reruns add nothing; blocked gyms are skipped")
    void nudgeStep() {
        Gym blocked = fx.gymB().gym();
        blocked.setStatus(GymStatus.BLOCKED);
        gymRepository.save(blocked);

        inactivityNudgeStep.run(today);
        inactivityNudgeStep.run(today);
        inactivityNudgeStep.run(today.plusDays(1));
        assertThat(nudges(idle)).hasSize(1);
        assertThat(nudges(idle).get(0).getSentVia()).isEqualTo(Notification.Channel.IN_APP);
        // M5.2: the text is a COMEBACK template in the member's Buddy language (default Hinglish)
        List<String> comeback = buddyTemplateRepository
                .findByCategoryAndLanguageAndActiveTrueOrderByIdAsc(BuddyCategory.COMEBACK, BuddyLanguage.HINGLISH).stream()
                .map(t -> t.getMessageText().replace("{days}", "10")).toList();
        assertThat(nudges(idle).get(0).getMessage()).isIn(comeback);
        assertThat(nudges(idle2)).hasSize(1);
        assertThat(nudges(logger)).isEmpty();
        assertThat(nudges(visitor)).isEmpty();
        assertThat(nudges(idleBlocked)).isEmpty();
        verify(emailService, never()).sendNotification(org.mockito.ArgumentMatchers.eq(idle.getEmail()), anyString(), anyString());

        log(idle, today.minusDays(8));                     // came back once, then went quiet again: a new stretch
        inactivityNudgeStep.run(today);
        assertThat(nudges(idle)).hasSize(2);
    }

    @Test
    @DisplayName("purge step deletes announcements expired more than 30 days ago only")
    void purgeAnnouncements() {
        Instant now = Instant.now();
        Announcement old = announcement(now.minus(Duration.ofDays(60)), now.minus(Duration.ofDays(31)));
        Announcement recent = announcement(now.minus(Duration.ofDays(20)), now.minus(Duration.ofDays(1)));
        purgeExpiredAnnouncementsStep.run(today);
        assertThat(announcementRepository.findById(old.getId())).isEmpty();
        assertThat(announcementRepository.findById(recent.getId())).isPresent();
    }

    private Announcement announcement(Instant created, Instant expires) {
        return announcementRepository.save(Announcement.builder().gymId(fx.gymA().gym().getId()).title("T").message("M")
                .createdAt(created).expiresAt(expires).build());
    }
}
