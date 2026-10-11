package com.pulseport.jobs;

import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.MemberProfileRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.util.List;

/**
 * Spec 4.10 step 5: resets the current streak of members who logged neither yesterday nor today.
 * The longest streak is kept. Running it again finds nothing new; a back-filled day later restores
 * the streak through StreakEngine on the next log.
 */
@Component
class StreakResetStep extends PerItemStep<Long> {

    private final MemberProfileRepository memberProfileRepository;
    private final DailyHealthLogRepository dailyRepository;

    StreakResetStep(PlatformTransactionManager transactionManager, MemberProfileRepository memberProfileRepository,
                    DailyHealthLogRepository dailyRepository) {
        super(transactionManager);
        this.memberProfileRepository = memberProfileRepository;
        this.dailyRepository = dailyRepository;
    }

    @Override
    public String name() {
        return "STREAKS_RESET";
    }

    @Override
    public int order() {
        return 700;
    }

    @Override
    protected List<Long> candidates(LocalDate today) {
        return memberProfileRepository.findStreakHoldersWithoutLogSince(today.minusDays(1));
    }

    @Override
    protected boolean process(Long memberId, LocalDate today) {
        MemberProfile profile = memberProfileRepository.findById(memberId).orElse(null);
        if (profile == null || profile.getCurrentStreak() == 0) {
            return false;
        }
        LocalDate last = dailyRepository.findLastLogDate(memberId);
        if (last != null && !last.isBefore(today.minusDays(1))) {
            return false;
        }
        profile.setCurrentStreak(0);
        memberProfileRepository.save(profile);
        return true;
    }

    @Override
    protected String describe(Long memberId) {
        return "member " + memberId;
    }
}
