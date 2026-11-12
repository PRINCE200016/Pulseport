package com.pulseport.memberreport;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.PlatformTime;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.jobs.DailyJobStep;
import com.pulseport.jobs.StepResult;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Pulsy's member reports (D97) in the daily job: on Monday last week's and on the 1st last month's, in
 * each gym's time zone, catching up on the next two days. Gyms go one at a time under their owner's
 * tenant context, members one at a time (each in its own transactions), in batches; reports that exist
 * are skipped, so reruns change nothing. The AI writes at most {@code aiPerRun} reports a run (within the
 * platform cap); members it would write for wait for the next run, and on the last catch-up day get the
 * rules text. Then up to {@code emailsPerRun} pending report emails go out.
 */
@Component
@Slf4j
class MemberReportsStep implements DailyJobStep {

    static final int CATCH_UP_DAYS = 2;
    static final int BATCH = 200;

    private final GymRepository gymRepository;
    private final UserRepository userRepository;
    private final MemberReportRepository repository;
    private final MemberReportGenerator generator;
    private final MemberReportProperties properties;
    private final Clock clock;
    private final TransactionTemplate readTx;

    MemberReportsStep(GymRepository gymRepository, UserRepository userRepository, MemberReportRepository repository,
                      MemberReportGenerator generator, MemberReportProperties properties, Clock clock,
                      PlatformTransactionManager transactionManager) {
        this.gymRepository = gymRepository;
        this.userRepository = userRepository;
        this.repository = repository;
        this.generator = generator;
        this.properties = properties;
        this.clock = clock;
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    @Override
    public String name() {
        return "MEMBER_REPORTS";
    }

    @Override
    public int order() {
        return 960;
    }

    @Override
    public StepResult run(LocalDate today) {
        MemberReportGenerator.AiBudget budget = new MemberReportGenerator.AiBudget(properties.aiPerRun());
        int emailsLeft = properties.emailsPerRun();
        int candidates = 0;
        int changed = 0;
        int skipped = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();
        TenantContext.TenantData caller = TenantContext.get();
        try {
            for (Gym gym : gymRepository.findByStatusOrderByIdAsc(GymStatus.ACTIVE)) {
                User owner = userRepository.findByGymIdAndRole(gym.getId(), Role.GYM_OWNER).orElse(null);
                TenantContext.set(owner == null ? null : owner.getId(), Role.GYM_OWNER, gym.getId(), null);
                ZoneId zone = ZoneId.of(gym.getTimezone());
                long shift = ChronoUnit.DAYS.between(PlatformTime.today(clock), LocalDate.now(clock.withZone(zone)));
                LocalDate local = today.plusDays(shift);
                for (ReportPeriod period : ReportPeriod.values()) {
                    int day = period.dayOfPeriod(local);
                    if (day > CATCH_UP_DAYS) continue;
                    LocalDate start = period.previousStart(local);
                    boolean lastChance = day == CATCH_UP_DAYS;
                    List<User> members = readTx.execute(s -> userRepository.findReportMembers(
                            period.end(start).plusDays(1).atStartOfDay(zone).toInstant()));
                    for (int from = 0; from < members.size(); from += BATCH) {
                        List<User> batch = members.subList(from, Math.min(members.size(), from + BATCH));
                        Set<Long> done = readTx.execute(s -> repository.findMembersWithReport(period, start,
                                batch.stream().map(User::getId).toList()));
                        for (User member : batch) {
                            if (done.contains(member.getId())) continue;
                            candidates++;
                            try {
                                MemberReportGenerator.Outcome outcome = generator.make(member, gym, period, start, budget, lastChance);
                                if (outcome == MemberReportGenerator.Outcome.AI || outcome == MemberReportGenerator.Outcome.RULES) changed++;
                                else skipped++;
                            } catch (RuntimeException e) {
                                log.error("Daily job step {} failed for member {}", name(), member.getId(), e);
                                failed++;
                                if (errors.size() < StepResult.MAX_ERRORS) {
                                    errors.add("member " + member.getId() + ": " + e.getClass().getSimpleName() + ": " + e.getMessage());
                                }
                            }
                        }
                    }
                }
                try {
                    emailsLeft -= generator.sendPending(gym.getName(), emailsLeft);
                } catch (RuntimeException e) {
                    log.error("Report emails failed for gym {}", gym.getId(), e);
                    failed++;
                    if (errors.size() < StepResult.MAX_ERRORS) errors.add("gym " + gym.getId() + " emails: " + e.getClass().getSimpleName());
                }
            }
        } finally {
            if (caller == null) TenantContext.clear();
            else TenantContext.set(caller);
        }
        return new StepResult(name(), candidates, changed, skipped, failed, List.copyOf(errors));
    }
}
