package com.pulseport.jobs;

import com.pulseport.auth.User;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.MemberProfileRepository;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

/** M5.1: the daily step resets broken streaks only, keeps the longest, and a rerun changes nothing. */
class StreakResetStepIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private StreakResetStep step;
    @Autowired private MemberProfileRepository memberProfileRepository;
    @Autowired private DailyHealthLogRepository dailyRepository;

    private void profile(User m, int current, int longest) {
        memberProfileRepository.save(MemberProfile.builder().userId(m.getId()).gymId(m.getGymId()).branchId(m.getBranchId())
                .currentStreak(current).longestStreak(longest).healthDataConsent(true).build());
    }

    private void log(User m, LocalDate date) {
        dailyRepository.save(DailyHealthLog.builder().gymId(m.getGymId()).branchId(m.getBranchId()).memberId(m.getId())
                .logDate(date).steps(1000).createdAt(Instant.now()).build());
    }

    private MemberProfile reload(User m) {
        return memberProfileRepository.findById(m.getId()).orElseThrow();
    }

    @Test
    @DisplayName("missed yesterday: reset to 0; logged yesterday or today: kept; rerun is a no-op")
    void resetsBrokenStreaksOnce() {
        TenantFixture fx = createTenantFixture();
        User broken = fx.gymA().branch1().members().get(0);
        User yesterday = fx.gymA().branch1().members().get(1);
        User today = fx.gymB().branch1().members().get(0);
        profile(broken, 5, 9);
        log(broken, TODAY.minusDays(2));
        profile(yesterday, 3, 3);
        log(yesterday, TODAY.minusDays(1));
        profile(today, 1, 4);
        log(today, TODAY);

        StepResult first = step.run(TODAY);
        assertThat(first.step()).isEqualTo("STREAKS_RESET");
        assertThat(first.failed()).isZero();
        assertThat(first.changed()).isGreaterThanOrEqualTo(1);
        assertThat(reload(broken).getCurrentStreak()).isZero();
        assertThat(reload(broken).getLongestStreak()).isEqualTo(9);
        assertThat(reload(yesterday).getCurrentStreak()).isEqualTo(3);
        assertThat(reload(today).getCurrentStreak()).isEqualTo(1);

        StepResult second = step.run(TODAY);
        assertThat(second.changed()).isZero();
        assertThat(reload(broken).getLongestStreak()).isEqualTo(9);
    }
}
